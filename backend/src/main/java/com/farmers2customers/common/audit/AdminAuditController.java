package com.farmers2customers.common.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.store.service.OutletScopeService;

/**
 * Administrative audit trail. SUPER_ADMIN/BUSINESS_OWNER read everything;
 * OUTLET_MANAGER is restricted to outlets they are assigned to and must
 * specify a storeId (ROLE_PERMISSION_MATRIX: own-outlet audit only).
 */
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER')")
public class AdminAuditController {

    private final AuditLogRepository auditLogRepository;
    private final OutletScopeService outletScope;
    private final AuditLogMapper auditLogMapper;

    public AdminAuditController(AuditLogRepository auditLogRepository, OutletScopeService outletScope,
                                AuditLogMapper auditLogMapper) {
        this.auditLogRepository = auditLogRepository;
        this.outletScope = outletScope;
        this.auditLogMapper = auditLogMapper;
    }

    @GetMapping
    public Page<AuditLogResponse> search(@AuthenticationPrincipal AppUserPrincipal principal,
                                 @RequestParam(required = false) String entityType,
                                 @RequestParam(required = false) String entityId,
                                 @RequestParam(required = false) Long storeId,
                                 @RequestParam(required = false) Long actorId,
                                 @PageableDefault(size = 25) Pageable pageable) {
        if (!OutletScopeService.isAllOutlet(principal.roles())) {
            if (storeId == null) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "storeId is required for outlet-scoped roles");
            }
            if (!outletScope.hasAccess(principal.userId(), principal.roles(), storeId)) {
                throw ApiException.forbidden(ErrorCode.FORBIDDEN, "No access to this outlet");
            }
        }
        return auditLogMapper.toPage(auditLogRepository.search(entityType, entityId, storeId, actorId, pageable));
    }
}
