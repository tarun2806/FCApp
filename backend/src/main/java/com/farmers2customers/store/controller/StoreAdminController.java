package com.farmers2customers.store.controller;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.audit.AuditLogRepository;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.geo.service.RoadIsochroneService;
import com.farmers2customers.store.dto.DeliveryZoneInput;
import com.farmers2customers.store.dto.DeliveryZoneResponse;
import com.farmers2customers.store.dto.HoursConfigDto;
import com.farmers2customers.store.dto.HoursUpdateRequest;
import com.farmers2customers.store.dto.LocationUpdateRequest;
import com.farmers2customers.store.dto.ServiceAreaInput;
import com.farmers2customers.store.dto.ServiceAreaResponse;
import com.farmers2customers.store.dto.ServiceAreaStatusRequest;
import com.farmers2customers.store.dto.StaffInput;
import com.farmers2customers.store.dto.StaffResponse;
import com.farmers2customers.store.dto.StoreAdminDto;
import com.farmers2customers.store.dto.StoreInput;
import com.farmers2customers.store.dto.ZoneCheckRequest;
import com.farmers2customers.store.dto.ZoneCheckResponse;
import com.farmers2customers.serviceability.dto.ZonePreviewResponse;
import com.farmers2customers.serviceability.service.StoreDiscoveryService;
import com.farmers2customers.store.service.DeliveryZoneService;
import com.farmers2customers.store.service.OutletScopeService;
import com.farmers2customers.store.service.ServiceAreaService;
import com.farmers2customers.store.service.StoreManagementService;
import com.farmers2customers.user.entity.User;

import jakarta.validation.Valid;

/** Admin outlet/staff/settings management. All endpoints are staff-only. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF',"
        + "'INVENTORY_STAFF','SUPPORT_STAFF','FINANCE_STAFF','DISPATCHER','SUPPORT_AGENT')")
public class StoreAdminController {

    private final StoreManagementService storeService;
    private final ServiceAreaService serviceAreaService;
    private final DeliveryZoneService deliveryZoneService;
    private final StoreDiscoveryService storeDiscoveryService;
    private final OutletScopeService outletScopeService;
    private final AuditService auditService;
    private final AuditLogRepository auditLogRepository;
    private final RoadIsochroneService roadIsochroneService;

    public StoreAdminController(StoreManagementService storeService, ServiceAreaService serviceAreaService,
                                DeliveryZoneService deliveryZoneService,
                                StoreDiscoveryService storeDiscoveryService,
                                OutletScopeService outletScopeService, AuditService auditService,
                                AuditLogRepository auditLogRepository,
                                RoadIsochroneService roadIsochroneService) {
        this.storeService = storeService;
        this.serviceAreaService = serviceAreaService;
        this.deliveryZoneService = deliveryZoneService;
        this.storeDiscoveryService = storeDiscoveryService;
        this.outletScopeService = outletScopeService;
        this.auditService = auditService;
        this.auditLogRepository = auditLogRepository;
        this.roadIsochroneService = roadIsochroneService;
    }

    private void audit(AppUserPrincipal p, String action, String entityType, String entityId, Long storeId) {
        auditService.record(new AuditService.AuditEntry(p.userId(), "USER", action, entityType,
                entityId, storeId, null, null, null));
    }

    @GetMapping("/stores")
    public List<StoreAdminDto> listStores(@AuthenticationPrincipal AppUserPrincipal principal) {
        boolean all = OutletScopeService.isAllOutlet(principal.roles());
        return storeService.listForStaff(outletScopeService.storeIdsForUser(principal.userId(), principal.roles()), all);
    }

    @PostMapping("/stores")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
    public ResponseEntity<StoreAdminDto> createStore(@AuthenticationPrincipal AppUserPrincipal principal,
                                                     @Valid @RequestBody StoreInput input) {
        StoreAdminDto created = storeService.create(input);
        audit(principal, "STORE_CREATED", "store", String.valueOf(created.id()), created.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/stores/{storeId}")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF','ORDER_STAFF','SUPPORT_STAFF')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public StoreAdminDto getStore(@AuthenticationPrincipal AppUserPrincipal principal,
                                  @PathVariable Long storeId) {
        requireAccess(principal, storeId);
        return storeService.getAdmin(storeId,
                outletScopeService.storeIdsForUser(principal.userId(), principal.roles()),
                OutletScopeService.isAllOutlet(principal.roles()));
    }

    @PutMapping("/stores/{storeId}")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public StoreAdminDto updateStore(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @PathVariable Long storeId, @Valid @RequestBody StoreInput input) {
        requireAccess(principal, storeId);
        StoreAdminDto updated = storeService.update(storeId, input);
        audit(principal, "STORE_UPDATED", "store", String.valueOf(storeId), storeId);
        return updated;
    }

    /**
     * Manual physical-location confirmation from the map picker. Only
     * outlet-management roles may confirm; coordinates are range-validated,
     * audited, and protected by optimistic locking against concurrent edits.
     */
    @PutMapping("/stores/{storeId}/location")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public StoreAdminDto confirmLocation(@AuthenticationPrincipal AppUserPrincipal principal,
                                         @PathVariable Long storeId,
                                         @Valid @RequestBody LocationUpdateRequest input) {
        requireAccess(principal, storeId);
        StoreAdminDto updated = storeService.confirmLocation(storeId,
                input.latitude(), input.longitude(), principal.userId());
        auditService.record(new AuditService.AuditEntry(principal.userId(), "USER",
                "STORE_LOCATION_CONFIRMED", "store", String.valueOf(storeId), storeId, null, null,
                "{\"latitude\":" + input.latitude() + ",\"longitude\":" + input.longitude() + "}"));
        return updated;
    }

    @PutMapping("/stores/{storeId}/status")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public StoreAdminDto setStatus(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @PathVariable Long storeId,
                                   @RequestBody Map<String, Object> body) {
        requireAccess(principal, storeId);
        String offlineReason = body.get("offlineReason") == null ? null : String.valueOf(body.get("offlineReason"));
        Instant offlineUntil = parseInstant(body.get("expectedReopenAt"));
        StoreAdminDto updated = storeService.setStatus(storeId, (String) body.get("status"),
                body.get("acceptingOrders") == null ? null : Boolean.valueOf(body.get("acceptingOrders").toString()),
                offlineReason, offlineUntil, principal.userId());
        String details = "{\"operatingStatus\":\"" + updated.operatingStatus() + "\""
                + (offlineReason != null ? ",\"offlineReason\":\"" + offlineReason.replace("\"", "'") + "\"" : "")
                + (offlineUntil != null ? ",\"expectedReopenAt\":\"" + offlineUntil + "\"" : "") + "}";
        auditService.record(new AuditService.AuditEntry(principal.userId(), "USER",
                "STORE_STATUS_CHANGED", "store", String.valueOf(storeId), storeId, null, null, details));
        return updated;
    }

    /** Operating-status history for an outlet, sourced from the audit trail. */
    @GetMapping("/stores/{storeId}/status-history")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF','ORDER_STAFF','SUPPORT_STAFF')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public List<Map<String, Object>> statusHistory(@AuthenticationPrincipal AppUserPrincipal principal,
                                                   @PathVariable Long storeId) {
        requireAccess(principal, storeId);
        return auditLogRepository.search("store", String.valueOf(storeId), storeId, null,
                        org.springframework.data.domain.Pageable.ofSize(50))
                .getContent().stream()
                .filter(a -> a.getAction() != null && a.getAction().startsWith("STORE_STATUS"))
                .map(a -> Map.<String, Object>of(
                        "at", a.getCreatedAt(),
                        "action", a.getAction(),
                        "actorId", a.getActorId() == null ? "" : a.getActorId(),
                        "details", a.getDetailsJson() == null ? "" : a.getDetailsJson()))
                .toList();
    }

    private static Instant parseInstant(Object v) {
        if (v == null) return null;
        try {
            // offline_until is MySQL datetime(6): microsecond precision, and the
            // server rounds half-up on write. Normalize to the same precision so
            // the API echoes exactly what is persisted.
            return Instant.parse(String.valueOf(v))
                    .plusNanos(500).truncatedTo(ChronoUnit.MICROS);
        } catch (Exception e) {
            throw com.farmers2customers.common.error.ApiException.badRequest(
                    com.farmers2customers.common.error.ErrorCode.VALIDATION_ERROR,
                    "expectedReopenAt must be an ISO-8601 timestamp");
        }
    }

    // ---------- service areas ----------

    @GetMapping("/stores/{storeId}/service-areas")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF','ORDER_STAFF','SUPPORT_STAFF')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public List<ServiceAreaResponse> listServiceAreas(@AuthenticationPrincipal AppUserPrincipal principal,
                                                      @PathVariable Long storeId,
                                                      @RequestParam(required = false) Boolean active,
                                                      @RequestParam(required = false) String pincode,
                                                      @RequestParam(required = false) String q) {
        requireAccess(principal, storeId);
        return serviceAreaService.list(storeId, active, pincode, q);
    }

    @PostMapping("/stores/{storeId}/service-areas")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public ResponseEntity<ServiceAreaResponse> createServiceArea(@AuthenticationPrincipal AppUserPrincipal principal,
                                                                 @PathVariable Long storeId,
                                                                 @Valid @RequestBody ServiceAreaInput input) {
        requireAccess(principal, storeId);
        ServiceAreaResponse created = serviceAreaService.create(storeId, input);
        audit(principal, "SERVICE_AREA_CREATED", "store_service_area",
                String.valueOf(created.id()), storeId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/stores/{storeId}/service-areas/{areaId}")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public ServiceAreaResponse updateServiceArea(@AuthenticationPrincipal AppUserPrincipal principal,
                                                 @PathVariable Long storeId,
                                                 @PathVariable Long areaId,
                                                 @Valid @RequestBody ServiceAreaInput input) {
        requireAccess(principal, storeId);
        ServiceAreaResponse updated = serviceAreaService.update(storeId, areaId, input);
        audit(principal, "SERVICE_AREA_UPDATED", "store_service_area",
                String.valueOf(areaId), storeId);
        return updated;
    }

    @PutMapping("/stores/{storeId}/service-areas/{areaId}/status")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public ServiceAreaResponse setServiceAreaStatus(@AuthenticationPrincipal AppUserPrincipal principal,
                                                    @PathVariable Long storeId,
                                                    @PathVariable Long areaId,
                                                    @Valid @RequestBody ServiceAreaStatusRequest request) {
        requireAccess(principal, storeId);
        ServiceAreaResponse updated = serviceAreaService.setStatus(storeId, areaId, request.active());
        audit(principal, "SERVICE_AREA_STATUS_CHANGED", "store_service_area",
                String.valueOf(areaId), storeId);
        return updated;
    }

    @DeleteMapping("/stores/{storeId}/service-areas/{areaId}")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteServiceArea(@AuthenticationPrincipal AppUserPrincipal principal,
                                  @PathVariable Long storeId,
                                  @PathVariable Long areaId) {
        requireAccess(principal, storeId);
        serviceAreaService.delete(storeId, areaId);
        audit(principal, "SERVICE_AREA_DELETED", "store_service_area",
                String.valueOf(areaId), storeId);
    }

    // ---------- delivery zones (polygon boundaries) ----------

    @GetMapping("/stores/{storeId}/delivery-zones")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF','ORDER_STAFF','SUPPORT_STAFF')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public List<DeliveryZoneResponse> listDeliveryZones(@AuthenticationPrincipal AppUserPrincipal principal,
                                                        @PathVariable Long storeId) {
        requireAccess(principal, storeId);
        return deliveryZoneService.list(storeId);
    }

    @PostMapping("/stores/{storeId}/delivery-zones/check")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF','ORDER_STAFF','SUPPORT_STAFF')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public ZoneCheckResponse checkDeliveryZone(@AuthenticationPrincipal AppUserPrincipal principal,
                                               @PathVariable Long storeId,
                                               @Valid @RequestBody ZoneCheckRequest input) {
        requireAccess(principal, storeId);
        return deliveryZoneService.check(storeId, input);
    }

    /**
     * Cross-outlet test point: evaluates a coordinate against EVERY outlet's
     * zones/coverage using the same logic as customer store discovery, and
     * reports which outlet would actually be selected and why.
     */
    @PostMapping("/delivery-zones/preview")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public ZonePreviewResponse previewDeliveryZones(@Valid @RequestBody ZoneCheckRequest input) {
        return storeDiscoveryService.preview(input == null ? null : input.latitude(),
                input == null ? null : input.longitude());
    }

    public record RoadRadiusRequest(double latitude, double longitude, double radiusKm) {}

    /** Computes a road-network reachable polygon for the given driving distance (km). */
    @PostMapping("/delivery-zones/road-radius")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public RoadIsochroneService.RoadRadiusResult roadRadius(@RequestBody RoadRadiusRequest req) {
        if (req == null
                || !Double.isFinite(req.latitude()) || req.latitude() < -90 || req.latitude() > 90
                || !Double.isFinite(req.longitude()) || req.longitude() < -180 || req.longitude() > 180
                || !Double.isFinite(req.radiusKm()) || req.radiusKm() < 0.2 || req.radiusKm() > 50) {
            throw com.farmers2customers.common.error.ApiException.badRequest(
                    com.farmers2customers.common.error.ErrorCode.VALIDATION_ERROR,
                    "Valid latitude, longitude, and radiusKm (0.2–50) are required");
        }
        return roadIsochroneService.compute(req.latitude(), req.longitude(), req.radiusKm());
    }

    @PostMapping("/stores/{storeId}/delivery-zones")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public ResponseEntity<DeliveryZoneResponse> createDeliveryZone(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long storeId,
            @Valid @RequestBody DeliveryZoneInput input) {
        requireAccess(principal, storeId);
        DeliveryZoneResponse created = deliveryZoneService.create(storeId, input, principal.userId());
        audit(principal, "DELIVERY_ZONE_CREATED", "delivery_zone",
                String.valueOf(created.id()), storeId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/stores/{storeId}/delivery-zones/{zoneId}")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public DeliveryZoneResponse updateDeliveryZone(@AuthenticationPrincipal AppUserPrincipal principal,
                                                   @PathVariable Long storeId,
                                                   @PathVariable Long zoneId,
                                                   @Valid @RequestBody DeliveryZoneInput input) {
        requireAccess(principal, storeId);
        DeliveryZoneResponse updated = deliveryZoneService.update(storeId, zoneId, input);
        audit(principal, "DELIVERY_ZONE_UPDATED", "delivery_zone",
                String.valueOf(zoneId), storeId);
        return updated;
    }

    @PutMapping("/stores/{storeId}/delivery-zones/{zoneId}/status")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public DeliveryZoneResponse setDeliveryZoneStatus(@AuthenticationPrincipal AppUserPrincipal principal,
                                                      @PathVariable Long storeId,
                                                      @PathVariable Long zoneId,
                                                      @RequestBody Map<String, Boolean> body) {
        requireAccess(principal, storeId);
        boolean active = body != null && Boolean.TRUE.equals(body.get("active"));
        DeliveryZoneResponse updated = deliveryZoneService.setActive(storeId, zoneId, active);
        audit(principal, active ? "DELIVERY_ZONE_ENABLED" : "DELIVERY_ZONE_DISABLED",
                "delivery_zone", String.valueOf(zoneId), storeId);
        return updated;
    }

    @DeleteMapping("/stores/{storeId}/delivery-zones/{zoneId}")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDeliveryZone(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @PathVariable Long storeId,
                                   @PathVariable Long zoneId) {
        requireAccess(principal, storeId);
        deliveryZoneService.delete(storeId, zoneId);
        audit(principal, "DELIVERY_ZONE_DELETED", "delivery_zone",
                String.valueOf(zoneId), storeId);
    }

    @GetMapping("/stores/{storeId}/hours")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF','ORDER_STAFF','SUPPORT_STAFF')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public HoursConfigDto getHours(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @PathVariable Long storeId) {
        requireAccess(principal, storeId);
        return storeService.getHours(storeId);
    }

    @PutMapping("/stores/{storeId}/hours")
    @PreAuthorize("(hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public HoursConfigDto updateHours(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @PathVariable Long storeId,
                                      @Valid @RequestBody HoursUpdateRequest request) {
        requireAccess(principal, storeId);
        HoursConfigDto updated = storeService.updateHours(storeId, request);
        audit(principal, "STORE_HOURS_UPDATED", "store", String.valueOf(storeId), storeId);
        return updated;
    }

    @GetMapping("/hours")
    public HoursConfigDto sharedHours() {
        // Shared hours are global config (storeId null scope is settings-only;
        // operating hours are per-store, so return empty shell for global keys).
        return storeService.getHours(null);
    }

    @PutMapping("/hours")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
    public HoursConfigDto updateSharedHours(@Valid @RequestBody HoursUpdateRequest request) {
        // Shared hours have no store row; operating hours are per-outlet.
        throw com.farmers2customers.common.error.ApiException.badRequest(
                com.farmers2customers.common.error.ErrorCode.VALIDATION_ERROR,
                "Shared hours are managed per outlet; use /admin/stores/{storeId}/hours");
    }

    @GetMapping("/staff")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
    public org.springframework.data.web.PagedModel<StaffResponse> listStaff(
            @PageableDefault(size = 20) Pageable pageable) {
        Page<User> page = storeService.listStaff(pageable);
        Map<Long, List<Long>> byUser = new java.util.HashMap<>();
        page.getContent().forEach(u -> byUser.put(u.getId(),
                outletScopeService.storeIdsForUser(u.getId(),
                        u.getRoles().stream().map(r -> r.getCode()).collect(java.util.stream.Collectors.toSet()))));
        Page<StaffResponse> mapped = page.map(u -> StaffResponse.from(u, byUser.getOrDefault(u.getId(), List.of())));
        return new org.springframework.data.web.PagedModel<>(mapped);
    }

    @PostMapping("/staff")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
    public ResponseEntity<StaffResponse> createStaff(@AuthenticationPrincipal AppUserPrincipal principal,
                                                     @Valid @RequestBody StaffInput input) {
        User u = storeService.createStaff(input);
        audit(principal, "STAFF_CREATED", "user", String.valueOf(u.getId()), null);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(StaffResponse.from(u, outletScopeService.storeIdsForUser(u.getId(), roleCodes(u))));
    }

    @PutMapping("/staff/{userId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
    public StaffResponse updateStaff(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @PathVariable Long userId, @Valid @RequestBody StaffInput input) {
        User u = storeService.updateStaff(userId, input);
        audit(principal, "STAFF_UPDATED", "user", String.valueOf(userId), null);
        return StaffResponse.from(u, outletScopeService.storeIdsForUser(u.getId(), roleCodes(u)));
    }

    private java.util.Set<String> roleCodes(User u) {
        return u.getRoles().stream().map(r -> r.getCode()).collect(java.util.stream.Collectors.toSet());
    }

    @GetMapping("/settings")
    public Map<String, String> getSettings(@AuthenticationPrincipal AppUserPrincipal principal,
                                           @RequestParam(required = false) Long storeId) {
        if (storeId != null) {
            requireAccess(principal, storeId);
        } else if (!OutletScopeService.isAllOutlet(principal.roles())) {
            throw com.farmers2customers.common.error.ApiException.forbidden(
                    com.farmers2customers.common.error.ErrorCode.FORBIDDEN, "Global settings require admin role");
        }
        return storeService.getSettings(storeId);
    }

    @PutMapping("/settings")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public Map<String, String> updateSettings(@AuthenticationPrincipal AppUserPrincipal principal,
                                              @RequestParam(required = false) Long storeId,
                                              @RequestBody Map<String, String> values) {
        if (storeId != null) {
            requireAccess(principal, storeId);
        } else if (!OutletScopeService.isAllOutlet(principal.roles())) {
            throw com.farmers2customers.common.error.ApiException.forbidden(
                    com.farmers2customers.common.error.ErrorCode.FORBIDDEN, "Global settings require admin role");
        }
        Map<String, String> updated = storeService.updateSettings(storeId, values);
        audit(principal, "SETTINGS_UPDATED", "store_settings",
                storeId == null ? "global" : String.valueOf(storeId), storeId);
        return updated;
    }

    private void requireAccess(AppUserPrincipal principal, Long storeId) {
        if (!outletScopeService.hasAccess(principal.userId(), principal.roles(), storeId)) {
            throw com.farmers2customers.common.error.ApiException.forbidden(
                    com.farmers2customers.common.error.ErrorCode.FORBIDDEN, "No access to this outlet");
        }
    }
}
