package com.farmers2customers.store.service;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.store.repository.StoreUserRepository;

/**
 * Outlet access scoping for staff. SUPER_ADMIN and BUSINESS_OWNER see every
 * outlet; all other staff roles (OUTLET_MANAGER, ORDER_STAFF, INVENTORY_STAFF,
 * SUPPORT_STAFF, DISPATCHER, SUPPORT_AGENT, ...) are limited to outlets where
 * they have a store_users membership row.
 *
 * store_users lookups are cached in Redis so method-level authorization
 * ({@code @outletGuard.canAccess}) does not hit MySQL on every request.
 * Entries are evicted whenever staff outlet assignments change; a short TTL
 * bounds staleness for out-of-band edits. Redis failures fall back to the
 * database — authorization must never fail open OR closed on cache errors
 * beyond what the DB itself would decide.
 */
@Service
@Transactional(readOnly = true)
public class OutletScopeService {

    private static final Logger log = LoggerFactory.getLogger(OutletScopeService.class);

    /** Roles with unrestricted cross-outlet access. */
    private static final Set<String> ALL_OUTLET_ROLES = Set.of("SUPER_ADMIN", "BUSINESS_OWNER");

    private static final String CACHE_PREFIX = "f2c:outlet-scope:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);

    private final StoreUserRepository storeUserRepository;
    private final ObjectProvider<StringRedisTemplate> redisProvider;

    public OutletScopeService(StoreUserRepository storeUserRepository,
                              ObjectProvider<StringRedisTemplate> redisProvider) {
        this.storeUserRepository = storeUserRepository;
        this.redisProvider = redisProvider;
    }

    public static boolean isAllOutlet(Set<String> roles) {
        return roles != null && roles.stream().anyMatch(ALL_OUTLET_ROLES::contains);
    }

    /**
     * Store ids the user may access; unrestricted callers get an empty marker
     * handled by callers via {@link #isAllOutlet}. Cached in Redis per user.
     */
    public List<Long> storeIdsForUser(Long userId, Set<String> roles) {
        if (userId == null) {
            return List.of();
        }
        List<Long> cached = readCache(userId);
        if (cached != null) {
            return cached;
        }
        List<Long> ids = storeUserRepository.findStoreIdsByUserId(userId);
        writeCache(userId, ids);
        return ids;
    }

    public boolean hasAccess(Long userId, Set<String> roles, Long storeId) {
        if (isAllOutlet(roles)) {
            return true;
        }
        if (storeId == null) {
            return false;
        }
        return storeIdsForUser(userId, roles).contains(storeId);
    }

    /** Drops the cached outlet mapping for a user (call after staff/outlet edits). */
    public void evictUser(Long userId) {
        if (userId == null) {
            return;
        }
        try {
            StringRedisTemplate redis = redisProvider.getIfAvailable();
            if (redis != null) {
                redis.delete(CACHE_PREFIX + userId);
            }
        } catch (RuntimeException e) {
            log.warn("Outlet-scope cache eviction failed for user {}: {}", userId, e.toString());
        }
    }

    private List<Long> readCache(Long userId) {
        try {
            StringRedisTemplate redis = redisProvider.getIfAvailable();
            if (redis == null) {
                return null;
            }
            String raw = redis.opsForValue().get(CACHE_PREFIX + userId);
            if (raw == null) {
                return null;
            }
            if (raw.isEmpty()) {
                return List.of();
            }
            return Arrays.stream(raw.split(","))
                    .map(String::trim).filter(s -> !s.isEmpty())
                    .map(Long::valueOf).collect(Collectors.toList());
        } catch (RuntimeException e) {
            log.warn("Outlet-scope cache read failed; falling back to DB: {}", e.toString());
            return null;
        }
    }

    private void writeCache(Long userId, List<Long> ids) {
        try {
            StringRedisTemplate redis = redisProvider.getIfAvailable();
            if (redis == null) {
                return;
            }
            String value = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
            redis.opsForValue().set(CACHE_PREFIX + userId, value, CACHE_TTL);
        } catch (RuntimeException e) {
            log.warn("Outlet-scope cache write failed: {}", e.toString());
        }
    }
}
