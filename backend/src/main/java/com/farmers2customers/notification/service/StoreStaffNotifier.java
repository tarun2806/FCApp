package com.farmers2customers.notification.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreUserRepository;

/**
 * In-app + push fan-out to every staff member mapped to an outlet
 * (store_users). Per-recipient failures are logged and swallowed — an
 * alerting problem must never roll back the business change that triggered
 * the notification.
 */
@Component
public class StoreStaffNotifier {

    private static final Logger log = LoggerFactory.getLogger(StoreStaffNotifier.class);

    private final StoreUserRepository storeUserRepository;
    private final NotificationService notificationService;

    public StoreStaffNotifier(StoreUserRepository storeUserRepository,
                              NotificationService notificationService) {
        this.storeUserRepository = storeUserRepository;
        this.notificationService = notificationService;
    }

    public void notifyStoreStaff(Long storeId, String type, String title, String body,
                                 String dataJson) {
        List<StoreUser> members = storeUserRepository.findByStoreId(storeId);
        if (members.isEmpty()) {
            log.warn("Staff notification '{}' for store {} has no recipients", type, storeId);
            return;
        }
        for (StoreUser su : members) {
            try {
                notificationService.notifyUser(su.getUserId(), type, title, body, dataJson);
            } catch (Exception e) {
                log.warn("Failed to notify staff user {} for {}: {}", su.getUserId(), type, e.getMessage());
            }
        }
    }
}
