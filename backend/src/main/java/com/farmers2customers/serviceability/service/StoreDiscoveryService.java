package com.farmers2customers.serviceability.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.geo.service.RoadIsochroneService;
import com.farmers2customers.serviceability.dto.StoreDiscoveryRequest;
import com.farmers2customers.serviceability.dto.StoreDiscoveryResponse;
import com.farmers2customers.serviceability.dto.StoreDiscoveryResponse.Location;
import com.farmers2customers.serviceability.dto.StoreDiscoveryResponse.Outlet;
import com.farmers2customers.serviceability.dto.ZonePreviewResponse;
import com.farmers2customers.store.entity.DeliveryZone;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreServiceArea;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.DeliveryZoneRepository;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreServiceAreaRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.service.StoreManagementService;
import com.farmers2customers.user.entity.Address;
import com.farmers2customers.user.service.AddressService;

/**
 * Automatic outlet discovery. A store is eligible only when it is ACTIVE,
 * accepts orders, has coordinates, and the customer location is within its
 * configured service radius (or matches a configured service-area pincode).
 * Outlets explicitly closed at the current time are excluded; outlets with
 * unconfigured hours report openNow=null rather than a fabricated value.
 * Ranking: distance, then configured delivery fee. Fee/ETA are null when the
 * business has not configured them — never invented.
 */
@Service
@Transactional(readOnly = true)
public class StoreDiscoveryService {

    private final StoreRepository storeRepository;
    private final StoreServiceAreaRepository serviceAreaRepository;
    private final DeliveryZoneRepository deliveryZoneRepository;
    private final StoreSettingRepository settingRepository;
    private final StoreManagementService storeManagementService;
    private final AddressService addressService;
    private final RoadIsochroneService roadIsochroneService;

    public StoreDiscoveryService(StoreRepository storeRepository,
                                 StoreServiceAreaRepository serviceAreaRepository,
                                 DeliveryZoneRepository deliveryZoneRepository,
                                 StoreSettingRepository settingRepository,
                                 StoreManagementService storeManagementService,
                                 AddressService addressService,
                                 RoadIsochroneService roadIsochroneService) {
        this.storeRepository = storeRepository;
        this.serviceAreaRepository = serviceAreaRepository;
        this.deliveryZoneRepository = deliveryZoneRepository;
        this.settingRepository = settingRepository;
        this.storeManagementService = storeManagementService;
        this.addressService = addressService;
        this.roadIsochroneService = roadIsochroneService;
    }

    public StoreDiscoveryResponse discover(StoreDiscoveryRequest req, Long userId) {
        ResolvedLocation loc = resolve(req, userId);
        if (loc == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Exactly one location source is required: latitude+longitude, addressId, or pincode");
        }

        List<Outlet> outlets = new ArrayList<>();
        List<StoreDiscoveryResponse.UnavailableOutlet> unavailable = new ArrayList<>();
        for (Store s : storeRepository.findAllByOrderByNameAsc()) {
            // Coverage is evaluated for every outlet first: unavailableOutlets
            // must only list outlets that actually serve this location, so a
            // customer can tell "no outlet here" apart from "outlet offline".
            Coverage cov = coverage(s, loc);
            if (cov == null) {
                continue;
            }
            Blocked blocked = blockedReason(s);
            if (blocked != null) {
                unavailable.add(new StoreDiscoveryResponse.UnavailableOutlet(s.getId(), s.getCode(),
                        s.getName(), s.getArea(), cov.distance(), blocked.text(), blocked.code()));
                continue;
            }
            Boolean openNow = storeManagementService.openNow(s.getId());
            if (Boolean.FALSE.equals(openNow)) {
                unavailable.add(new StoreDiscoveryResponse.UnavailableOutlet(s.getId(), s.getCode(),
                        s.getName(), s.getArea(), cov.distance(), "Outlet is currently closed",
                        "OUTLET_CLOSED"));
                continue; // explicitly closed now — not eligible
            }

            List<String> reasons = new ArrayList<>(cov.reasons());
            if (openNow == null) {
                reasons.add("Operating hours not configured");
            }
            BigDecimal fee = settingDecimal(s.getId(), "delivery_fee");
            Integer eta = settingInt(s.getId(), "eta_minutes");
            outlets.add(new Outlet(s.getId(), s.getCode(), s.getName(), s.getArea(), cov.distance(), eta, fee,
                    openNow, 0, false, reasons));
        }

        // Ranking: nearest outlet first (real distance when coordinates are
        // known), then configured delivery fee, then store id — fully
        // deterministic. Zone priority is NEVER part of this ordering: it
        // only resolves overlapping zones within one outlet.
        outlets.sort(Comparator
                .comparing((Outlet o) -> o.distanceKm() == null ? BigDecimal.valueOf(Double.MAX_VALUE) : o.distanceKm())
                .thenComparing(o -> o.deliveryFee() == null ? BigDecimal.valueOf(Double.MAX_VALUE) : o.deliveryFee())
                .thenComparing(Outlet::storeId));
        List<Outlet> ranked = new ArrayList<>();
        for (int i = 0; i < outlets.size(); i++) {
            Outlet o = outlets.get(i);
            ranked.add(new Outlet(o.storeId(), o.code(), o.name(), o.area(), o.distanceKm(), o.etaMinutes(),
                    o.deliveryFee(), o.openNow(), i + 1, i == 0, o.reasons()));
        }

        // Structured state for the customer UI — the frontend renders one of
        // DELIVERABLE / STORE_OFFLINE / NOT_DELIVERABLE and never has to
        // infer it from human-readable reason strings.
        String status;
        String statusReason = null;
        if (!ranked.isEmpty()) {
            status = "DELIVERABLE";
        } else if (!unavailable.isEmpty()) {
            status = "STORE_OFFLINE";
            statusReason = unavailable.get(0).reasonCode();
        } else {
            status = "NOT_DELIVERABLE";
            statusReason = "NO_COVERAGE";
        }
        return new StoreDiscoveryResponse(!ranked.isEmpty(), status, statusReason,
                new Location(loc.lat, loc.lng, loc.resolvedAddress), ranked,
                ranked.isEmpty() ? null : ranked.get(0).storeId(), List.copyOf(unavailable));
    }

    /** Coverage result for one outlet at the resolved location. */
    private record Coverage(BigDecimal distance, List<String> reasons) {}

    /**
     * Does this outlet's configured coverage contain the customer location?
     * Returns null when it does not serve the location at all. Active polygon
     * zones are the authoritative boundary when configured; otherwise the
     * service radius (coordinates) or service-area pincode applies.
     */
    private Coverage coverage(Store s, ResolvedLocation loc) {
        BigDecimal distance = null;
        BigDecimal radius = radiusFor(s.getId());
        boolean coordMatch = false;
        String zoneMatchName = null;
        // Distance/coverage only trusts manually confirmed physical
        // coordinates — provisional geocoded values never qualify an outlet.
        if (loc.lat != null && loc.lng != null && s.isLocationConfirmed()
                && s.getLatitude() != null && s.getLongitude() != null) {
            distance = BigDecimal.valueOf(StoreManagementService.haversineKm(
                    loc.lat, loc.lng, s.getLatitude(), s.getLongitude()));
            coordMatch = radius != null
                    ? distance.compareTo(radius) <= 0
                    : true; // no radius configured: coordinate match only
        }
        List<DeliveryZone> activeZones = deliveryZoneRepository.findByStoreIdAndActiveTrue(s.getId());
        boolean pincodeMatched = false;
        if (!activeZones.isEmpty()) {
            coordMatch = false;
            if (loc.lat != null && loc.lng != null) {
                // Zones-win rule: when an outlet has active zones, ONLY a
                // polygon match counts — radius/pincode cannot override it.
                // Priority decides which overlapping zone is credited, never
                // whether the outlet covers the point.
                DeliveryZone match = com.farmers2customers.store.service.DeliveryZoneService
                        .matchingZones(activeZones, loc.lat.doubleValue(), loc.lng.doubleValue())
                        .stream().findFirst().orElse(null);
                if (match != null) {
                    coordMatch = true;
                    zoneMatchName = match.getName();
                }
            }
        } else if (!coordMatch && loc.pincode != null) {
            // Pincode service areas are a fallback/exception path: consulted
            // whenever coordinates did not already qualify the outlet.
            pincodeMatched = serviceAreaRepository.findByStoreIdAndActiveTrue(s.getId()).stream()
                    .anyMatch(a -> a.getPincode() != null && loc.pincode.equals(a.getPincode().trim()));
        }
        if (!coordMatch && !pincodeMatched) {
            return null;
        }
        List<String> reasons = new ArrayList<>();
        if (zoneMatchName != null) {
            reasons.add("Within delivery zone '" + zoneMatchName + "'");
        } else if (coordMatch && distance != null) {
            reasons.add("Within delivery radius (" + distance.setScale(1, java.math.RoundingMode.HALF_UP) + " km)");
        }
        if (pincodeMatched) {
            reasons.add("Service area covers pincode " + loc.pincode);
        }
        return new Coverage(distance, reasons);
    }

    /** Machine code + human text for an outlet that cannot take orders. */
    private record Blocked(String code, String text) {}

    /**
     * Why an outlet cannot accept orders right now, or null when it can.
     * Includes the admin-supplied offline reason/reopen time so customers see
     * the real explanation instead of a generic failure.
     */
    private Blocked blockedReason(Store s) {
        if (s.getStatus() != Store.Status.ACTIVE) {
            return new Blocked("OUTLET_INACTIVE",
                    "Outlet is " + s.getStatus().name().toLowerCase());
        }
        if (!s.isAcceptsOrders()) {
            StringBuilder sb = new StringBuilder("Outlet is not accepting orders");
            if (s.getOfflineReason() != null && !s.getOfflineReason().isBlank()) {
                sb.append(" — ").append(s.getOfflineReason().trim());
            }
            if (s.getOfflineUntil() != null) {
                sb.append("; expected back ").append(s.getOfflineUntil());
            }
            return new Blocked("OUTLET_NOT_ACCEPTING_ORDERS", sb.toString());
        }
        return null;
    }

    /** Coordinate-form alias for GET /serviceability. */
    public StoreDiscoveryResponse discoverByCoords(BigDecimal lat, BigDecimal lng) {
        return discover(new StoreDiscoveryRequest(lat, lng, null, null, null), null);
    }

    /** Saved-address discovery — caller must own the address. */
    public StoreDiscoveryResponse discoverForAddress(Long userId, Long addressId) {
        return discover(new StoreDiscoveryRequest(null, null, addressId, null, null), userId);
    }

    /**
     * Admin preview: evaluate a coordinate against every outlet using the
     * exact coverage/status/ranking logic of {@link #discover}. Zone priority
     * orders matching zones within an outlet only; the selected outlet is the
     * nearest eligible online outlet, identical to customer discovery.
     */
    public ZonePreviewResponse preview(BigDecimal lat, BigDecimal lng) {
        if (lat == null || lng == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "latitude and longitude are required");
        }
        if (lat.compareTo(BigDecimal.valueOf(-90)) < 0 || lat.compareTo(BigDecimal.valueOf(90)) > 0
                || lng.compareTo(BigDecimal.valueOf(-180)) < 0 || lng.compareTo(BigDecimal.valueOf(180)) > 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Coordinate out of range");
        }
        ResolvedLocation loc = new ResolvedLocation(lat, lng, null);
        List<Store> allStores = storeRepository.findAllByOrderByNameAsc();
        List<Store> geoStores = allStores.stream()
                .filter(s -> s.getLatitude() != null && s.getLongitude() != null)
                .toList();
        Map<Long, BigDecimal> roadDistByStore = new java.util.HashMap<>();
        if (!geoStores.isEmpty() && roadIsochroneService != null) {
            List<RoadIsochroneService.Point> origins = geoStores.stream()
                    .map(s -> new RoadIsochroneService.Point(
                            s.getLatitude().doubleValue(), s.getLongitude().doubleValue()))
                    .toList();
            List<BigDecimal> roadDistances = roadIsochroneService.drivingDistancesKm(
                    lat.doubleValue(), lng.doubleValue(), origins);
            if (roadDistances != null) {
                for (int i = 0; i < geoStores.size() && i < roadDistances.size(); i++) {
                    if (roadDistances.get(i) != null) {
                        roadDistByStore.put(geoStores.get(i).getId(), roadDistances.get(i));
                    }
                }
            }
        }
        List<ZonePreviewResponse.OutletCoverage> rows = new ArrayList<>();
        for (Store s : allStores) {
            Coverage cov = coverage(s, loc);
            List<DeliveryZone> activeZones = deliveryZoneRepository.findByStoreIdAndActiveTrue(s.getId());
            List<DeliveryZone> matches = com.farmers2customers.store.service.DeliveryZoneService
                    .matchingZones(activeZones, lat.doubleValue(), lng.doubleValue());
            List<ZonePreviewResponse.ZoneMatch> zoneMatches = new java.util.ArrayList<>();
            for (int i = 0; i < matches.size(); i++) {
                DeliveryZone z = matches.get(i);
                zoneMatches.add(new ZonePreviewResponse.ZoneMatch(z.getId(), z.getName(),
                        z.getPriority(), i == 0));
            }
            Blocked blocked = blockedReason(s);
            Boolean openNow = storeManagementService.openNow(s.getId());
            boolean closed = Boolean.FALSE.equals(openNow);
            String unavailableReason = blocked != null ? blocked.text()
                    : closed ? "Outlet is currently closed" : null;
            BigDecimal distKm = cov == null ? null : roadDistByStore.getOrDefault(s.getId(), cov.distance());
            rows.add(new ZonePreviewResponse.OutletCoverage(s.getId(), s.getName(),
                    s.getStatus().name(), s.isAcceptsOrders(),
                    distKm, cov != null, openNow,
                    unavailableReason, false, zoneMatches));
        }

        // Same winner as discover(): nearest eligible outlet by distance, then
        // delivery fee, then store id. Zone priority plays no part here.
        ZonePreviewResponse.OutletCoverage winner = rows.stream()
                .filter(r -> r.covered() && r.unavailableReason() == null)
                .min(Comparator
                        .comparing((ZonePreviewResponse.OutletCoverage r) ->
                                r.distanceKm() == null ? BigDecimal.valueOf(Double.MAX_VALUE) : r.distanceKm())
                        .thenComparing(r -> settingDecimal(r.storeId(), "delivery_fee") == null
                                ? BigDecimal.valueOf(Double.MAX_VALUE)
                                : settingDecimal(r.storeId(), "delivery_fee"))
                        .thenComparing(ZonePreviewResponse.OutletCoverage::storeId))
                .orElse(null);

        List<ZonePreviewResponse.OutletCoverage> finalRows = rows.stream()
                .map(r -> winner != null && r.storeId().equals(winner.storeId())
                        ? new ZonePreviewResponse.OutletCoverage(r.storeId(), r.storeName(), r.storeStatus(),
                                r.acceptsOrders(), r.distanceKm(), r.covered(), r.openNow(),
                                r.unavailableReason(), true, r.matchingZones())
                        : r)
                .toList();

        String message;
        if (winner != null) {
            message = "Covered by " + countCovering(rows) + " outlet(s); '"
                    + winner.storeName() + "' would be selected (nearest eligible online outlet).";
        } else if (rows.stream().anyMatch(r -> r.covered())) {
            message = "Covered by " + countCovering(rows)
                    + " outlet(s), but all covering outlets are offline, closed, or not accepting orders.";
        } else {
            message = "No outlet covers this point — no active zone, radius, or pincode rule matches.";
        }
        return new ZonePreviewResponse(lat, lng, finalRows,
                winner == null ? null : winner.storeId(), message);
    }

    private static long countCovering(List<ZonePreviewResponse.OutletCoverage> rows) {
        return rows.stream().filter(ZonePreviewResponse.OutletCoverage::covered).count();
    }

    private record ResolvedLocation(BigDecimal lat, BigDecimal lng, String pincode, String resolvedAddress) {
        ResolvedLocation(BigDecimal lat, BigDecimal lng, String pincode) {
            this(lat, lng, pincode, null);
        }
    }

    private ResolvedLocation resolve(StoreDiscoveryRequest req, Long userId) {
        int sources = 0;
        if (req.latitude() != null || req.longitude() != null) sources++;
        if (req.addressId() != null) sources++;
        if (req.pincode() != null && !req.pincode().isBlank()) sources++;
        if (sources != 1) {
            return null;
        }
        if (req.latitude() != null || req.longitude() != null) {
            if (req.latitude() == null || req.longitude() == null) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "latitude and longitude required together");
            }
            return new ResolvedLocation(req.latitude(), req.longitude(), null);
        }
        if (req.addressId() != null) {
            if (userId == null) {
                throw ApiException.unauthorized(ErrorCode.UNAUTHENTICATED, "Authentication required");
            }
            Address a = addressService.requireOwned(userId, req.addressId());
            String pin = a.getPincode() == null ? null : a.getPincode().trim();
            if (a.getLatitude() != null && a.getLongitude() != null) {
                return new ResolvedLocation(a.getLatitude(), a.getLongitude(), pin,
                        String.join(", ", java.util.stream.Stream.of(a.getLine1(), a.getLine2(), a.getArea(),
                                a.getCity(), a.getState(), a.getPincode()).filter(x -> x != null && !x.isBlank())
                                .toList()));
            }
            return new ResolvedLocation(null, null, pin);
        }
        return new ResolvedLocation(null, null, req.pincode().trim());
    }

    private BigDecimal radiusFor(Long storeId) {
        return settingRepository.findByStoreIdAndSettingKey(storeId, "delivery_radius_km")
                .map(s -> parseDecimal(s.getSettingValue()))
                .or(() -> serviceAreaRepository.findByStoreIdAndActiveTrue(storeId).stream()
                        .map(StoreServiceArea::getRadiusKm).filter(java.util.Objects::nonNull).findFirst())
                .orElse(null);
    }

    private BigDecimal settingDecimal(Long storeId, String key) {
        return settingRepository.findByStoreIdAndSettingKey(storeId, key)
                .map(s -> parseDecimal(s.getSettingValue())).orElse(null);
    }

    private Integer settingInt(Long storeId, String key) {
        return settingRepository.findByStoreIdAndSettingKey(storeId, key)
                .map(s -> {
                    try { return Integer.valueOf(s.getSettingValue().trim()); }
                    catch (NumberFormatException e) { return null; }
                }).orElse(null);
    }

    private BigDecimal parseDecimal(String v) {
        try { return new BigDecimal(v.trim()); } catch (Exception e) { return null; }
    }
}
