package com.farmers2customers.store.geo;

import java.util.ArrayList;
import java.util.List;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

/**
 * GeoJSON polygon helpers: validation on write and ray-casting
 * point-in-polygon for delivery-coverage checks. Coordinates are
 * [longitude, latitude] pairs per the GeoJSON spec. Only single-ring
 * (no-hole) polygons are supported — sufficient for delivery boundaries.
 * Points exactly on an edge/vertex follow the even-odd ray-casting rule —
 * boundary hits are measure-zero and may be reported either way; callers
 * should not rely on boundary inclusion.
 */
public final class PolygonGeometry {

    private PolygonGeometry() {}

    public record Point(double lng, double lat) {}

    /** Parsed outer ring of a GeoJSON Polygon boundary. */
    public record Polygon(List<Point> ring) {

        public boolean contains(double lng, double lat) {
            boolean inside = false;
            int n = ring.size();
            for (int i = 0, j = n - 1; i < n; j = i++) {
                Point a = ring.get(i), b = ring.get(j);
                if ((a.lat() > lat) != (b.lat() > lat)
                        && lng < (b.lng() - a.lng()) * (lat - a.lat()) / (b.lat() - a.lat()) + a.lng()) {
                    inside = !inside;
                }
            }
            return inside;
        }
    }

    /**
     * Validates and parses {@code {"type":"Polygon","coordinates":[[[lng,lat],...]]}}.
     * Rejects malformed JSON, wrong types, out-of-range coordinates, unclosed
     * rings, too-few vertices, and self-intersecting rings.
     */
    public static Polygon parse(String boundaryJson) {
        if (boundaryJson == null || boundaryJson.isBlank()) {
            throw bad("Boundary geometry is required");
        }
        tools.jackson.databind.JsonNode root;
        try {
            root = new tools.jackson.databind.ObjectMapper().readTree(boundaryJson);
        } catch (Exception e) {
            throw bad("Boundary is not valid JSON: " + e.getMessage());
        }
        if (!"Polygon".equals(root.path("type").asString())) {
            throw bad("Only GeoJSON Polygon boundaries are supported");
        }
        var coords = root.path("coordinates");
        if (!coords.isArray() || coords.isEmpty() || !coords.get(0).isArray()) {
            throw bad("Polygon coordinates must be an array of rings");
        }
        if (coords.size() > 1) {
            throw bad("Holes in delivery boundaries are not supported — draw a single ring");
        }
        var ring = coords.get(0);
        if (!ring.isArray() || ring.size() < 4) {
            throw bad("Polygon ring needs at least 4 positions (closed)");
        }
        List<Point> points = new ArrayList<>(ring.size());
        for (var p : ring) {
            if (!p.isArray() || p.size() != 2 || !p.get(0).isNumber() || !p.get(1).isNumber()) {
                throw bad("Each position must be [longitude, latitude]");
            }
            double lng = p.get(0).asDouble(), lat = p.get(1).asDouble();
            if (lng < -180 || lng > 180 || lat < -90 || lat > 90) {
                throw bad("Coordinate out of range: [" + lng + "," + lat + "]");
            }
            points.add(new Point(lng, lat));
        }
        Point first = points.get(0), last = points.get(points.size() - 1);
        if (first.lng() != last.lng() || first.lat() != last.lat()) {
            throw bad("Polygon ring must be closed (first and last position identical)");
        }
        if (selfIntersects(points)) {
            throw bad("Polygon boundary intersects itself");
        }
        return new Polygon(points);
    }

    /** Convenience for coverage checks. */
    public static boolean contains(String boundaryJson, double lng, double lat) {
        return parse(boundaryJson).contains(lng, lat);
    }

    private static boolean selfIntersects(List<Point> ring) {
        // Segments are (ring[i], ring[i+1]) for i in 0..n-1; the closing vertex
        // duplicates ring[0] and is excluded from the segment list.
        int n = ring.size() - 1;
        for (int i = 0; i < n; i++) {
            Point a = ring.get(i), b = ring.get(i + 1);
            for (int j = i + 1; j < n; j++) {
                // Skip segments sharing an endpoint (adjacent in the ring).
                if (j == i + 1 || (i == 0 && j == n - 1)) continue;
                if (segmentsIntersect(a, b, ring.get(j), ring.get(j + 1))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean segmentsIntersect(Point a, Point b, Point c, Point d) {
        double d1 = cross(c, d, a), d2 = cross(c, d, b), d3 = cross(a, b, c), d4 = cross(a, b, d);
        return ((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0))
                && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0));
    }

    private static double cross(Point o, Point a, Point b) {
        return (a.lng() - o.lng()) * (b.lat() - o.lat()) - (a.lat() - o.lat()) * (b.lng() - o.lng());
    }

    private static ApiException bad(String msg) {
        return ApiException.badRequest(ErrorCode.VALIDATION_ERROR, msg);
    }
}
