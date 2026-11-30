package com.farmers2customers.notification.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.farmers2customers.notification.entity.DeviceToken;
import com.farmers2customers.notification.entity.Notification;

/**
 * Default push sender until a real FCM/APNs integration is configured.
 * Logs metadata only (never bodies — they may contain order details) and
 * reports failure so {@code NotificationService} marks nothing as delivered.
 */
@Component
public class NoopPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(NoopPushSender.class);

    @Override
    public boolean send(DeviceToken device, Notification notification) {
        log.debug("Push send (noop): device={} platform={} notification={}",
                device.getId(), device.getPlatform(), notification.getId());
        return false;
    }
}
