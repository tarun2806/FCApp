package com.farmers2customers.store.service;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.store.dto.DeliveryZoneInput;
import com.farmers2customers.store.dto.DeliveryZoneResponse;
import com.farmers2customers.store.dto.ZoneCheckRequest;
import com.farmers2customers.store.dto.ZoneCheckResponse;
import com.farmers2customers.store.entity.DeliveryZone;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.geo.PolygonGeometry;
import com.farmers2customers.store.repository.DeliveryZoneRepository;
import com.farmers2customers.store.repository.StoreRepository;

/**
 * Admin CRUD for outlet delivery-zone polygons. Every write validates the
 * GeoJSON boundary (closed ring, in-range coords, no self-intersection).
 * Audit logging happens in the controller, matching service-area endpoints.
 * Coverage checks run read-side in StoreDiscoveryService.
 *
 * Zone priority semantics: lower number = higher priority, evaluated ONLY
 * among active zones of the SAME outlet to decide which overlapping zone is
 * credited. Priority is never compared across outlets — outlet selection is
 * decided by coverage + operating status + distance in StoreDiscoveryService.
 * Ties on priority break by ascending zone id (stable, deterministic).
 */
@Service
public class DeliveryZoneService {

    /** Evaluation order for zones within one outlet: priority ASC (1 = highest), then id ASC. */
    public static final Comparator<DeliveryZone> ZONE_MATCH_ORDER = Comparator
            .comparingInt(DeliveryZone::getPriority)
            .thenComparing(DeliveryZone::getId);

    private final DeliveryZoneRepository zoneRepository;
    private final StoreRepository storeRepository;

    public DeliveryZoneService(DeliveryZoneRepository zoneRepository, StoreRepository storeRepository) {
        this.zoneRepository = zoneRepository;
        this.storeRepository = storeRepository;
    }

    @Transactional(readOnly = true)
    public List<DeliveryZoneResponse> list(Long storeId) {
        requireStore(storeId);
        return zoneRepository.findByStoreId(storeId).stream()
                .sorted(ZONE_MATCH_ORDER.thenComparing(DeliveryZone::getName))
                .map(DeliveryZoneService::toResponse).toList();
    }

    @Transactional
    public DeliveryZoneResponse create(Long storeId, DeliveryZoneInput input, Long actorId) {
        requireStore(storeId);
        DeliveryZone zone = DeliveryZone.polygon(storeId, input.name().trim(),
                canonicalBoundary(input.boundary()),
                input.active() == null || input.active(),
                input.priority() == null ? nextPriority(storeId) : input.priority(), actorId);
        return toResponse(zoneRepository.save(zone));
    }

    @Transactional
    public DeliveryZoneResponse update(Long storeId, Long zoneId, DeliveryZoneInput input) {
        DeliveryZone zone = zoneRepository.findByIdAndStoreId(zoneId, storeId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Delivery zone not found"));
        zone.update(input.name().trim(), canonicalBoundary(input.boundary()),
                input.active() == null ? zone.isActive() : input.active(),
                input.priority() == null ? zone.getPriority() : input.priority());
        return toResponse(zoneRepository.save(zone));
    }

    @Transactional
    public DeliveryZoneResponse setActive(Long storeId, Long zoneId, boolean active) {
        DeliveryZone zone = zoneRepository.findByIdAndStoreId(zoneId, storeId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Delivery zone not found"));
        zone.setActive(active);
        return toResponse(zoneRepository.save(zone));
    }

    @Transactional
    public void delete(Long storeId, Long zoneId) {
        DeliveryZone zone = zoneRepository.findByIdAndStoreId(zoneId, storeId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Delivery zone not found"));
        zoneRepository.delete(zone);
    }

    /**
     * All ACTIVE zones (from the given candidate set — callers pass the
     * outlet's active zones) that contain the point, in evaluation order:
     * priority ASC (1 = highest), then zone id ASC. Malformed persisted
     * boundaries are skipped rather than breaking the check.
     */
    public static List<DeliveryZone> matchingZones(List<DeliveryZone> activeZones, double lat, double lng) {
        return activeZones.stream()
                .sorted(ZONE_MATCH_ORDER)
                .filter(z -> {
                    try {
                        return PolygonGeometry.contains(z.getBoundaryJson(), lng, lat);
                    } catch (ApiException malformed) {
                        return false;
                    }
                })
                .toList();
    }

    /** Next priority for a new zone: one above the current maximum (min 1). */
    private int nextPriority(Long storeId) {
        return zoneRepository.findByStoreId(storeId).stream()
                .mapToInt(DeliveryZone::getPriority).max().orElse(0) + 1;
    }

    /**
     * Admin "test point": is this coordinate inside one of the outlet's ACTIVE
     * zones, and can the outlet currently take orders? Read-only — inactive
     * zones never count, matching StoreDiscoveryService coverage rules.
     */
    @Transactional(readOnly = true)
    public ZoneCheckResponse check(Long storeId, ZoneCheckRequest req) {
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Outlet not found"));
        double[] ll = validatedPoint(req);
        double lat = ll[0], lng = ll[1];
        List<DeliveryZone> zones = zoneRepository.findByStoreIdAndActiveTrue(storeId);
        List<DeliveryZone> matches = matchingZones(zones, lat, lng);
        DeliveryZone hit = matches.isEmpty() ? null : matches.get(0);
        boolean online = store.getStatus() == Store.Status.ACTIVE && store.isAcceptsOrders();
        String reason;
        if (hit == null) {
            reason = zones.isEmpty()
                    ? "No active delivery zones — radius/pincode fallback applies instead"
                    : "Point is outside every active delivery zone";
        } else if (store.getStatus() != Store.Status.ACTIVE) {
            reason = "Inside zone '" + hit.getName() + "' but outlet is "
                    + store.getStatus().name().toLowerCase();
        } else if (!store.isAcceptsOrders()) {
            reason = "Inside zone '" + hit.getName() + "' but outlet is not accepting orders";
        } else {
            reason = "Inside zone '" + hit.getName() + "' — outlet can deliver here";
        }
        return new ZoneCheckResponse(hit != null, hit == null ? null : hit.getId(),
                hit == null ? null : hit.getName(), hit == null ? null : hit.getPriority(),
                store.getName(), store.getStatus().name(), store.isAcceptsOrders(), reason);
    }

    private double[] validatedPoint(ZoneCheckRequest req) {
        if (req == null || req.latitude() == null || req.longitude() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "latitude and longitude are required");
        }
        double lat = req.latitude().doubleValue(), lng = req.longitude().doubleValue();
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Coordinate out of range");
        }
        return new double[]{lat, lng};
    }

    /** Validates the boundary and returns canonical GeoJSON for storage. */
    private String canonicalBoundary(String boundary) {
        PolygonGeometry.Polygon poly = PolygonGeometry.parse(boundary);
        StringBuilder sb = new StringBuilder("{\"type\":\"Polygon\",\"coordinates\":[[");
        for (int i = 0; i < poly.ring().size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('[').append(poly.ring().get(i).lng()).append(',')
                    .append(poly.ring().get(i).lat()).append(']');
        }
        return sb.append("]]}").toString();
    }

    private void requireStore(Long storeId) {
        if (!storeRepository.existsById(storeId)) {
            throw ApiException.notFound(ErrorCode.NOT_FOUND, "Outlet not found");
        }
    }

    private static DeliveryZoneResponse toResponse(DeliveryZone z) {
        return new DeliveryZoneResponse(z.getId(), z.getStoreId(), z.getName(), z.getBoundaryType(),
                z.getBoundaryJson(), z.isActive(), z.getPriority(), z.getCreatedAt(), z.getUpdatedAt());
    }
}
