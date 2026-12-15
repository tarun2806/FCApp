package com.farmers2customers.notification.service;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.notification.entity.DeviceToken;
import com.farmers2customers.notification.entity.Notification;
import com.farmers2customers.notification.push.PushSender;
import com.farmers2customers.notification.repository.DeviceTokenRepository;
import com.farmers2customers.notification.repository.NotificationRepository;

@Service
@Transactional
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final Set<String> PLATFORMS = Set.of("ANDROID", "IOS", "WEB");

    private final NotificationRepository notificationRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final PushSender pushSender;
    private final io.micrometer.core.instrument.MeterRegistry meters;
    private final int deadTokenFailureThreshold;

    public NotificationService(NotificationRepository notificationRepository,
                               DeviceTokenRepository deviceTokenRepository,
                               PushSender pushSender,
                               io.micrometer.core.instrument.MeterRegistry meters,
                               @org.springframework.beans.factory.annotation.Value(
                                       "${f2c.push.dead-token-failures:5}") int deadTokenFailureThreshold) {
        this.notificationRepository = notificationRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.pushSender = pushSender;
        this.meters = meters;
        this.deadTokenFailureThreshold = deadTokenFailureThreshold;
    }

    @Transactional(readOnly = true)
    public Page<Notification> listForUser(Long userId, boolean unreadOnly, Pageable pageable) {
        if (unreadOnly) {
            return notificationRepository
                    .findByUserIdAndStatusNotOrderByCreatedAtDesc(userId, "READ", pageable);
        }
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    public Notification markRead(Long userId, Long notificationId) {
        Notification n = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Notification not found"));
        if (!"READ".equals(n.getStatus())) n.markRead();
        return notificationRepository.save(n);
    }

    public DeviceToken registerDevice(Long userId, String platform, String token) {
        String p = platform == null ? "" : platform.toUpperCase();
        if (!PLATFORMS.contains(p)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "platform must be ANDROID, IOS or WEB");
        }
        if (token == null || token.isBlank() || token.length() > 500) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "token is required");
        }
        DeviceToken d = deviceTokenRepository
                .findByUserIdAndPlatformAndToken(userId, p, token.trim())
                .orElseGet(() -> DeviceToken.of(userId, p, token.trim()));
        d.setActive(true);
        return deviceTokenRepository.save(d);
    }

    public void unregisterDevice(Long userId, String token) {
        DeviceToken d = deviceTokenRepository.findByUserIdAndToken(userId, token)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Device token not found"));
        d.setActive(false);
        deviceTokenRepository.save(d);
    }

    /**
     * Creates an in-app notification for a user and fans out to registered
     * push devices when the channel is PUSH (or always for IN_APP + PUSH pair).
     * Used by order/payment/delivery event wiring.
     */
    public Notification notifyUser(Long userId, String type, String title, String body, String dataJson) {
        Notification inApp = Notification.of(userId, type, "IN_APP", title, body, dataJson);
        inApp.markSent();
        notificationRepository.save(inApp);

        // Fan out to registered push devices using the same logical notification —
        // no separate PUSH row, so the customer's feed isn't double-counted.
        List<DeviceToken> devices = deviceTokenRepository.findByUserIdAndActiveTrue(userId);
        if (!devices.isEmpty()) {
            boolean allOk = devices.stream().allMatch(d -> deliverPush(d, inApp));
            if (!allOk) {
                log.warn("Push delivery failed for notification {} (user {})", inApp.getId(), userId);
            }
        }
        return inApp;
    }

    /**
     * CRM-44: single push attempt with per-token failure hygiene — counts
     * consecutive failures and deactivates tokens past the dead-token
     * threshold (provider-reported dead tokens surface as send failures).
     */
    private boolean deliverPush(DeviceToken d, Notification n) {
        boolean ok;
        try {
            ok = pushSender.send(d, n);
        } catch (Exception e) {
            ok = false;
        }
        if (ok) {
            io.micrometer.core.instrument.Counter.builder("f2c.push.delivered")
                    .register(meters).increment();
            if (d.getFailureCount() > 0) {
                d.setFailureCount(0);
                d.setLastFailureAt(null);
                deviceTokenRepository.save(d);
            }
            return true;
        }
        io.micrometer.core.instrument.Counter.builder("f2c.push.failed")
                .register(meters).increment();
        d.setFailureCount(d.getFailureCount() + 1);
        d.setLastFailureAt(Instant.now());
        if (d.getFailureCount() >= deadTokenFailureThreshold) {
            d.setActive(false);
            log.info("Device token {} deactivated after {} consecutive push failures",
                    d.getId(), d.getFailureCount());
        }
        deviceTokenRepository.save(d);
        return false;
    }

    /**
     * Schedules an IN_APP notification for later delivery (CRM quiet hours).
     * The dispatchDue sweep marks it sent and fans out to push devices.
     */
    public Notification scheduleForUser(Long userId, String type, String title, String body,
                                        String dataJson, Instant scheduledAt) {
        Notification n = Notification.of(userId, type, "IN_APP", title, body, dataJson);
        n.setScheduledAt(scheduledAt);
        return notificationRepository.save(n);
    }

    /** Order-status change notification (IN_APP + push fan-out). */
    public void orderStatusChanged(Long userId, Long orderId, String orderNumber, String status, String note) {
        String title = "Order " + orderNumber + " " + status;
        String body = note == null || note.isBlank()
                ? "Your order is now " + status.toLowerCase()
                : note;
        String data = "{\"orderId\":" + orderId + ",\"status\":\"" + status + "\"}";
        try {
            notifyUser(userId, "ORDER_STATUS", title, body, data);
        } catch (Exception e) {
            // Notification failure must never break the order transition.
            log.warn("Failed to create order notification for order {}: {}", orderId, e.getMessage());
        }
    }

    /** Dispatch scheduled notifications that are due. Intended for a @Scheduled job. */
    public int dispatchDue() {
        List<Notification> due = notificationRepository
                .findByStatusAndScheduledAtBefore("PENDING", Instant.now());
        int sent = 0;
        for (Notification n : due) {
            try {
                if ("IN_APP".equals(n.getChannel()) || n.getUserId() == null) {
                    n.markSent();
                    // IN_APP rows still get a best-effort push fan-out so
                    // scheduled engagement messages reach devices too.
                    if (n.getUserId() != null) {
                        for (DeviceToken d : deviceTokenRepository
                                .findByUserIdAndActiveTrue(n.getUserId())) {
                            deliverPush(d, n);
                        }
                    }
                } else {
                    List<DeviceToken> devices = deviceTokenRepository.findByUserIdAndActiveTrue(n.getUserId());
                    boolean ok = !devices.isEmpty()
                            && devices.stream().allMatch(d -> deliverPush(d, n));
                    if (ok) n.markSent(); else n.markFailed();
                }
                notificationRepository.save(n);
                sent++;
            } catch (Exception e) {
                n.markFailed();
                notificationRepository.save(n);
                log.warn("Notification {} dispatch failed: {}", n.getId(), e.getMessage());
            }
        }
        return sent;
    }
}
