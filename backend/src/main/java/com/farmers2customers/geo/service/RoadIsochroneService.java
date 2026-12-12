package com.farmers2customers.geo.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Computes a road-network reachable polygon (isochrone) around an outlet for
 * a target driving distance in kilometres using a single OSRM table query.
 * Falls back to a straight-line circle if the routing service is unreachable.
 */
@Service
public class RoadIsochroneService {

    public record Point(double lat, double lng) {}

    public record RoadRadiusResult(double radiusKm, String mode, List<Point> points) {}

    private static final Logger log = LoggerFactory.getLogger(RoadIsochroneService.class);
    private static final int BEARINGS = 16;
    private static final double[] FRACTIONS = {0.35, 0.55, 0.75, 0.90, 1.05};

    private final RestClient restClient;
    private final String osrmBaseUrl;

    @Autowired
    public RoadIsochroneService(@Value("${f2c.geo.osrm.base-url:https://router.project-osrm.org}") String osrmBaseUrl) {
        this(osrmBaseUrl, defaultRestClient());
    }

    RoadIsochroneService(String osrmBaseUrl, RestClient restClient) {
        this.osrmBaseUrl = osrmBaseUrl == null ? "" : osrmBaseUrl.replaceAll("/+$", "");
        this.restClient = restClient;
    }

    private static RestClient defaultRestClient() {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(Duration.ofSeconds(3));
        rf.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(rf).build();
    }

    private static void validateCoords(double lat, double lng) {
        if (!Double.isFinite(lat) || lat < -90.0 || lat > 90.0) {
            throw new IllegalArgumentException("Latitude must be between -90 and 90");
        }
        if (!Double.isFinite(lng) || lng < -180.0 || lng > 180.0) {
            throw new IllegalArgumentException("Longitude must be between -180 and 180");
        }
    }

    public RoadRadiusResult compute(double centerLat, double centerLng, double radiusKm) {
        validateCoords(centerLat, centerLng);
        if (!Double.isFinite(radiusKm) || radiusKm < 0.2 || radiusKm > 50.0) {
            throw new IllegalArgumentException("radiusKm must be between 0.2 and 50");
        }
        double targetMeters = radiusKm * 1000.0;
        double dLatUnit = 1.0 / 111.32;
        double dLngUnit = 1.0 / (111.32 * Math.max(0.1, Math.cos(Math.toRadians(centerLat))));

        List<Point> candidates = new ArrayList<>(BEARINGS * FRACTIONS.length);
        for (int b = 0; b < BEARINGS; b++) {
            double angle = (2.0 * Math.PI * b) / BEARINGS;
            double sinA = Math.sin(angle);
            double cosA = Math.cos(angle);
            for (double f : FRACTIONS) {
                double distKm = radiusKm * f;
                candidates.add(new Point(
                        round6(centerLat + distKm * dLatUnit * sinA),
                        round6(centerLng + distKm * dLngUnit * cosA)));
            }
        }

        double[] roadMeters = queryOsrmDistances(centerLat, centerLng, candidates);
        if (roadMeters == null || !hasAnyValidPositiveDistance(roadMeters)) {
            return new RoadRadiusResult(radiusKm, "STRAIGHT_LINE_FALLBACK",
                    straightCircle(centerLat, centerLng, radiusKm, dLatUnit, dLngUnit));
        }

        List<Point> polygon = new ArrayList<>(BEARINGS);
        for (int b = 0; b < BEARINGS; b++) {
            double angle = (2.0 * Math.PI * b) / BEARINGS;
            double sinA = Math.sin(angle);
            double cosA = Math.cos(angle);
            int base = b * FRACTIONS.length;

            double chosenFrac = FRACTIONS[0];
            boolean foundUnder = false;
            for (int k = 0; k < FRACTIONS.length; k++) {
                double d = roadMeters[base + k];
                if (Double.isNaN(d) || d <= 0) {
                    continue;
                }
                if (d <= targetMeters) {
                    chosenFrac = FRACTIONS[k];
                    foundUnder = true;
                } else {
                    if (k > 0 && foundUnder) {
                        double prevD = roadMeters[base + k - 1];
                        double prevFrac = FRACTIONS[k - 1];
                        if (!Double.isNaN(prevD) && d > prevD) {
                            double ratio = (targetMeters - prevD) / (d - prevD);
                            chosenFrac = prevFrac + ratio * (FRACTIONS[k] - prevFrac);
                        }
                    } else if (!foundUnder) {
                        chosenFrac = Math.max(0.15, FRACTIONS[0] * (targetMeters / d));
                    }
                    break;
                }
            }

            double finalKm = radiusKm * Math.min(chosenFrac, 1.0);
            polygon.add(new Point(
                    clampLat(round6(centerLat + finalKm * dLatUnit * sinA)),
                    clampLng(round6(centerLng + finalKm * dLngUnit * cosA))));
        }

        return new RoadRadiusResult(radiusKm, "ROAD_NETWORK", polygon);
    }

    private static boolean hasAnyValidPositiveDistance(double[] roadMeters) {
        for (double d : roadMeters) {
            if (Double.isFinite(d) && d > 0) return true;
        }
        return false;
    }

    /**
     * Computes driving distances in km from each origin to the target coordinate
     * using one OSRM table request. Returns null when routing is unavailable.
     */
    @SuppressWarnings("unchecked")
    public List<BigDecimal> drivingDistancesKm(double targetLat, double targetLng, List<Point> origins) {
        validateCoords(targetLat, targetLng);
        if (osrmBaseUrl.isBlank() || origins == null || origins.isEmpty()) {
            return null;
        }
        for (Point p : origins) {
            if (p == null) {
                throw new IllegalArgumentException("Origin point must not be null");
            }
            validateCoords(p.lat(), p.lng());
        }
        StringBuilder coords = new StringBuilder();
        StringBuilder sources = new StringBuilder();
        for (int i = 0; i < origins.size(); i++) {
            Point p = origins.get(i);
            coords.append(p.lng()).append(',').append(p.lat()).append(';');
            if (i > 0) sources.append(';');
            sources.append(i);
        }
        coords.append(targetLng).append(',').append(targetLat);
        int destIdx = origins.size();
        String url = osrmBaseUrl + "/table/v1/driving/" + coords
                + "?sources=" + sources + "&destinations=" + destIdx + "&annotations=distance";
        try {
            Map<String, Object> body = restClient.get().uri(url).retrieve().body(Map.class);
            if (body == null || !"Ok".equals(body.get("code"))) {
                return null;
            }
            Object distancesObj = body.get("distances");
            if (!(distancesObj instanceof List<?> rows) || rows.size() < origins.size()) {
                return null;
            }
            List<BigDecimal> out = new ArrayList<>(origins.size());
            for (int i = 0; i < origins.size(); i++) {
                if (rows.get(i) instanceof List<?> row && !row.isEmpty() && row.get(0) instanceof Number n) {
                    double meters = n.doubleValue();
                    if (Double.isFinite(meters) && meters >= 0) {
                        out.add(BigDecimal.valueOf(meters / 1000.0).setScale(2, RoundingMode.HALF_UP));
                    } else {
                        out.add(null);
                    }
                } else {
                    out.add(null);
                }
            }
            return out;
        } catch (Exception e) {
            log.warn("OSRM driving distance lookup failed: {}", e.getMessage());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private double[] queryOsrmDistances(double centerLat, double centerLng, List<Point> candidates) {
        if (osrmBaseUrl.isBlank()) {
            return null;
        }
        StringBuilder coords = new StringBuilder();
        coords.append(centerLng).append(',').append(centerLat);
        for (Point p : candidates) {
            coords.append(';').append(p.lng()).append(',').append(p.lat());
        }
        String url = osrmBaseUrl + "/table/v1/driving/" + coords + "?sources=0&annotations=distance";
        try {
            Map<String, Object> body = restClient.get().uri(url).retrieve().body(Map.class);
            if (body == null || !"Ok".equals(body.get("code"))) {
                return null;
            }
            Object distancesObj = body.get("distances");
            if (!(distancesObj instanceof List<?> rows) || rows.isEmpty()) {
                return null;
            }
            if (!(rows.get(0) instanceof List<?> row) || row.size() < candidates.size() + 1) {
                return null;
            }
            double[] result = new double[candidates.size()];
            for (int i = 0; i < candidates.size(); i++) {
                Object v = row.get(i + 1);
                result[i] = v instanceof Number n ? n.doubleValue() : Double.NaN;
            }
            return result;
        } catch (Exception e) {
            log.warn("OSRM road-isochrone lookup failed, using straight-line fallback: {}", e.getMessage());
            return null;
        }
    }

    private static List<Point> straightCircle(double lat, double lng, double km, double dLat, double dLng) {
        List<Point> pts = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            double angle = (2.0 * Math.PI * i) / 32;
            pts.add(new Point(
                    clampLat(round6(lat + km * dLat * Math.sin(angle))),
                    clampLng(round6(lng + km * dLng * Math.cos(angle)))));
        }
        return pts;
    }

    private static double clampLat(double lat) {
        return Math.max(-90.0, Math.min(90.0, lat));
    }

    private static double clampLng(double lng) {
        return Math.max(-180.0, Math.min(180.0, lng));
    }

    private static double round6(double v) {
        return Math.round(v * 1_000_000.0) / 1_000_000.0;
    }
}
