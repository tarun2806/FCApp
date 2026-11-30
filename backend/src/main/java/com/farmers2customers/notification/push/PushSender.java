package com.farmers2customers.notification.push;

import com.farmers2customers.notification.entity.DeviceToken;
import com.farmers2customers.notification.entity.Notification;

/**
 * Push delivery transport (FCM/APNs fan-out). Returns true only when the
 * provider accepted the message for the device; callers treat false as a
 * delivery failure and log — push is best-effort and must never break the
 * originating business flow.
 */
public interface PushSender {

    boolean send(DeviceToken device, Notification notification);
}
