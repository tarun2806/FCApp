package com.farmers2customers.store.service;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.store.repository.StoreUserRepository;

/**
 * Outlet access scoping for staff. SUPER_ADMIN and BUSINESS_OWNER see every
 * outlet; all other staff roles are limited to outlets where they have a
 * store_users membership row.
 */
@Service
@Transactional(readOnly = true)
public class OutletScopeService {

    /** Roles with unrestricted cross-outlet access. */
    private static final Set<String> ALL_OUTLET_ROLES = Set.of("SUPER_ADMIN", "BUSINESS_OWNER");

    private final StoreUserRepository storeUserRepository;

    public OutletScopeService(StoreUserRepository storeUserRepository) {
        this.storeUserRepository = storeUserRepository;
    }

    public static boolean isAllOutlet(Set<String> roles) {
        return roles != null && roles.stream().anyMatch(ALL_OUTLET_ROLES::contains);
    }

    /** Store ids the user may access; unrestricted callers get an empty marker handled by callers via isAllOutlet. */
    public List<Long> storeIdsForUser(Long userId, Set<String> roles) {
        if (userId == null) {
            return List.of();
        }
        return storeUserRepository.findStoreIdsByUserId(userId);
    }

    public boolean hasAccess(Long userId, Set<String> roles, Long storeId) {
        if (isAllOutlet(roles)) {
            return true;
        }
        return storeIdsForUser(userId, roles).contains(storeId);
    }
}
