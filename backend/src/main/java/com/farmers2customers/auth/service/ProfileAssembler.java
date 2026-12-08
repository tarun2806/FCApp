package com.farmers2customers.auth.service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.farmers2customers.auth.dto.UserProfileDto;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.store.service.OutletScopeService;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;
import com.farmers2customers.user.service.UserAccount;
import com.farmers2customers.user.service.UserAccountService;

/**
 * Builds {@link UserProfileDto} from account projections, enriching staff
 * profiles with the store ids they are assigned to (api-contract §Auth).
 */
@Component
public class ProfileAssembler {

    private final UserAccountService userAccountService;
    private final UserRepository userRepository;
    private final StoreUserRepository storeUserRepository;
    private final StoreRepository storeRepository;

    public ProfileAssembler(UserAccountService userAccountService, UserRepository userRepository,
                            StoreUserRepository storeUserRepository, StoreRepository storeRepository) {
        this.userAccountService = userAccountService;
        this.userRepository = userRepository;
        this.storeUserRepository = storeUserRepository;
        this.storeRepository = storeRepository;
    }

    public UserProfileDto toProfile(UserAccount account) {
        Boolean emailVerified = userRepository.findById(account.id())
                .map(u -> u.getEmailVerifiedAt() != null)
                .orElse(false);
        return new UserProfileDto(account.id(), account.userType(), account.fullName(),
                account.phone(), account.email(), account.roles(), storeIds(account.id(), account.roles()),
                emailVerified);
    }

    public UserProfileDto toProfile(Long userId) {
        UserAccount account = userAccountService.findById(userId)
                .orElseThrow(() -> com.farmers2customers.common.error.ApiException
                        .notFound(com.farmers2customers.common.error.ErrorCode.NOT_FOUND,
                                "User not found"));
        return toProfile(account);
    }

    /** Fresh read including role entities — used where the entity (not the
     *  projection) is needed, e.g. profile endpoints returning current data. */
    public UserProfileDto toProfile(User user) {
        Set<String> roles = user.getRoles().stream()
                .map(r -> r.getCode())
                .collect(Collectors.toSet());
        return new UserProfileDto(user.getId(),
                user.getUserType() == null ? null : user.getUserType().name(),
                user.getFullName(), user.getPhone(), user.getEmail(), roles, storeIds(user.getId(), roles),
                user.getEmailVerifiedAt() != null);
    }

    private List<Long> storeIds(Long userId, Set<String> roles) {
        if (userId == null) {
            return List.of();
        }
        // All-outlet roles (SUPER_ADMIN, BUSINESS_OWNER) implicitly see every outlet.
        if (OutletScopeService.isAllOutlet(roles)) {
            return storeRepository.findAllByOrderByNameAsc().stream()
                    .map(s -> s.getId())
                    .toList();
        }
        return storeUserRepository.findByUserId(userId).stream()
                .map(su -> su.getStoreId())
                .toList();
    }
}
