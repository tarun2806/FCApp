package com.farmers2customers.store.controller;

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

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.store.dto.HoursConfigDto;
import com.farmers2customers.store.dto.HoursUpdateRequest;
import com.farmers2customers.store.dto.ServiceAreaInput;
import com.farmers2customers.store.dto.ServiceAreaResponse;
import com.farmers2customers.store.dto.ServiceAreaStatusRequest;
import com.farmers2customers.store.dto.StaffInput;
import com.farmers2customers.store.dto.StaffResponse;
import com.farmers2customers.store.dto.StoreAdminDto;
import com.farmers2customers.store.dto.StoreInput;
import com.farmers2customers.store.service.OutletScopeService;
import com.farmers2customers.store.service.ServiceAreaService;
import com.farmers2customers.store.service.StoreManagementService;
import com.farmers2customers.user.entity.User;

import jakarta.validation.Valid;

/** Admin outlet/staff/settings management. All endpoints are staff-only. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER') "
        + "or hasRole('BUSINESS_OWNER') or hasRole('INVENTORY_STAFF') or hasRole('ORDER_STAFF') "
        + "or hasRole('SUPPORT_STAFF')")
public class StoreAdminController {

    private final StoreManagementService storeService;
    private final ServiceAreaService serviceAreaService;
    private final OutletScopeService outletScopeService;
    private final AuditService auditService;

    public StoreAdminController(StoreManagementService storeService, ServiceAreaService serviceAreaService,
                                OutletScopeService outletScopeService, AuditService auditService) {
        this.storeService = storeService;
        this.serviceAreaService = serviceAreaService;
        this.outletScopeService = outletScopeService;
        this.auditService = auditService;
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
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('BUSINESS_OWNER')")
    public ResponseEntity<StoreAdminDto> createStore(@AuthenticationPrincipal AppUserPrincipal principal,
                                                     @Valid @RequestBody StoreInput input) {
        StoreAdminDto created = storeService.create(input);
        audit(principal, "STORE_CREATED", "store", String.valueOf(created.id()), created.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/stores/{storeId}")
    public StoreAdminDto getStore(@AuthenticationPrincipal AppUserPrincipal principal,
                                  @PathVariable Long storeId) {
        requireAccess(principal, storeId);
        return storeService.getAdmin(storeId,
                outletScopeService.storeIdsForUser(principal.userId(), principal.roles()),
                OutletScopeService.isAllOutlet(principal.roles()));
    }

    @PutMapping("/stores/{storeId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public StoreAdminDto updateStore(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @PathVariable Long storeId, @Valid @RequestBody StoreInput input) {
        requireAccess(principal, storeId);
        StoreAdminDto updated = storeService.update(storeId, input);
        audit(principal, "STORE_UPDATED", "store", String.valueOf(storeId), storeId);
        return updated;
    }

    @PutMapping("/stores/{storeId}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public StoreAdminDto setStatus(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @PathVariable Long storeId,
                                   @RequestBody Map<String, Object> body) {
        requireAccess(principal, storeId);
        StoreAdminDto updated = storeService.setStatus(storeId, (String) body.get("status"),
                body.get("acceptingOrders") == null ? null : Boolean.valueOf(body.get("acceptingOrders").toString()));
        audit(principal, "STORE_STATUS_CHANGED", "store", String.valueOf(storeId), storeId);
        return updated;
    }

    // ---------- service areas ----------

    @GetMapping("/stores/{storeId}/service-areas")
    public List<ServiceAreaResponse> listServiceAreas(@AuthenticationPrincipal AppUserPrincipal principal,
                                                      @PathVariable Long storeId,
                                                      @RequestParam(required = false) Boolean active,
                                                      @RequestParam(required = false) String pincode,
                                                      @RequestParam(required = false) String q) {
        requireAccess(principal, storeId);
        return serviceAreaService.list(storeId, active, pincode, q);
    }

    @PostMapping("/stores/{storeId}/service-areas")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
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
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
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
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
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
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteServiceArea(@AuthenticationPrincipal AppUserPrincipal principal,
                                  @PathVariable Long storeId,
                                  @PathVariable Long areaId) {
        requireAccess(principal, storeId);
        serviceAreaService.delete(storeId, areaId);
        audit(principal, "SERVICE_AREA_DELETED", "store_service_area",
                String.valueOf(areaId), storeId);
    }

    @GetMapping("/stores/{storeId}/hours")
    public HoursConfigDto getHours(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @PathVariable Long storeId) {
        requireAccess(principal, storeId);
        return storeService.getHours(storeId);
    }

    @PutMapping("/stores/{storeId}/hours")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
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
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('BUSINESS_OWNER')")
    public HoursConfigDto updateSharedHours(@Valid @RequestBody HoursUpdateRequest request) {
        // Shared hours have no store row; operating hours are per-outlet.
        throw com.farmers2customers.common.error.ApiException.badRequest(
                com.farmers2customers.common.error.ErrorCode.VALIDATION_ERROR,
                "Shared hours are managed per outlet; use /admin/stores/{storeId}/hours");
    }

    @GetMapping("/staff")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('BUSINESS_OWNER')")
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
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('BUSINESS_OWNER')")
    public ResponseEntity<StaffResponse> createStaff(@AuthenticationPrincipal AppUserPrincipal principal,
                                                     @Valid @RequestBody StaffInput input) {
        User u = storeService.createStaff(input);
        audit(principal, "STAFF_CREATED", "user", String.valueOf(u.getId()), null);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(StaffResponse.from(u, outletScopeService.storeIdsForUser(u.getId(), roleCodes(u))));
    }

    @PutMapping("/staff/{userId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('BUSINESS_OWNER')")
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
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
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
