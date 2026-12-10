package com.farmers2customers.common.event;

/**
 * Published after an admin outlet status transition commits. Consumed
 * post-commit by the delivery orchestration listener, which auto-dispatches
 * delivery on PACKED/READY_FOR_DISPATCH, marks bookings out-for-delivery on
 * OUT_FOR_DELIVERY, and closes/cancels bookings on terminal states.
 */
public record OrderStatusChangedEvent(Long orderId, Long storeId, String fromStatus, String toStatus) {
}
