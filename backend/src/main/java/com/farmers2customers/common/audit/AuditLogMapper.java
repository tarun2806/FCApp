package com.farmers2customers.common.audit;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;

/**
 * Maps {@link AuditLog} entities to {@link AuditLogResponse} DTOs, resolving
 * actor and store display names in two batch queries per page (no N+1).
 */
@Component
public class AuditLogMapper {

    private final UserRepository userRepository;
    private final StoreRepository storeRepository;

    public AuditLogMapper(UserRepository userRepository, StoreRepository storeRepository) {
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
    }

    public Page<AuditLogResponse> toPage(Page<AuditLog> page) {
        List<AuditLog> rows = page.getContent();
        Map<Long, User> actors = userRepository.findAllById(
                        rows.stream().map(AuditLog::getActorId).filter(java.util.Objects::nonNull)
                                .distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Store> stores = storeRepository.findAllById(
                        rows.stream().map(AuditLog::getStoreId).filter(java.util.Objects::nonNull)
                                .distinct().toList())
                .stream().collect(Collectors.toMap(Store::getId, Function.identity()));
        List<AuditLogResponse> mapped = rows.stream()
                .map(a -> toDto(a, actors.get(a.getActorId()), stores.get(a.getStoreId())))
                .toList();
        return new PageImpl<>(mapped, page.getPageable(), page.getTotalElements());
    }

    private AuditLogResponse toDto(AuditLog a, User actor, Store store) {
        return new AuditLogResponse(a.getId(), a.getActorId(), actorName(actor, a.getActorId()),
                a.getActorType(), a.getAction(), a.getEntityType(), a.getEntityId(), a.getStoreId(),
                storeName(store, a.getStoreId()), a.getIpAddress(), a.getUserAgent(),
                a.getDetailsJson(), a.getBeforeJson(), a.getAfterJson(), a.getCreatedAt());
    }

    /** fullName → email → masked phone → "User #id". */
    private String actorName(User actor, Long actorId) {
        if (actor == null) {
            return actorId == null ? null : "User #" + actorId;
        }
        if (actor.getFullName() != null && !actor.getFullName().isBlank()) {
            return actor.getFullName();
        }
        if (actor.getEmail() != null && !actor.getEmail().isBlank()) {
            return actor.getEmail();
        }
        String masked = com.farmers2customers.store.dto.StaffResponse.maskPhone(actor.getPhone());
        return masked != null ? masked : "User #" + actor.getId();
    }

    private String storeName(Store store, Long storeId) {
        if (store != null && store.getName() != null && !store.getName().isBlank()) {
            return store.getName();
        }
        return storeId == null ? null : "Store #" + storeId;
    }
}
