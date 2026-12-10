package com.farmers2customers.store.security;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.store.service.OutletScopeService;

/**
 * SpEL authorization bean for outlet-scoped admin endpoints:
 *
 * <pre>@PreAuthorize("@outletGuard.canAccess(authentication, #storeId)")</pre>
 *
 * SUPER_ADMIN and BUSINESS_OWNER pass for every outlet; all other staff roles
 * (OUTLET_MANAGER, ORDER_STAFF, INVENTORY_STAFF, SUPPORT_STAFF, DISPATCHER,
 * SUPPORT_AGENT, ...) must have a store_users mapping for the requested
 * storeId. Outlet mappings are cached in Redis (see {@link OutletScopeService}).
 * Fails closed: anonymous principals, customers, and unmapped staff are denied.
 */
@Component("outletGuard")
public class OutletGuard {

    private final OutletScopeService outletScope;

    public OutletGuard(OutletScopeService outletScope) {
        this.outletScope = outletScope;
    }

    public boolean canAccess(Authentication authentication, Long storeId) {
        if (authentication == null || !authentication.isAuthenticated() || storeId == null) {
            return false;
        }
        if (!(authentication.getPrincipal() instanceof AppUserPrincipal principal)
                || principal.userId() == null) {
            return false;
        }
        // Customers must never reach outlet-scoped admin surfaces even if a
        // stray store_users row ever existed for them.
        if ("CUSTOMER".equalsIgnoreCase(principal.userType())) {
            return false;
        }
        return outletScope.hasAccess(principal.userId(), principal.roles(), storeId);
    }
}
