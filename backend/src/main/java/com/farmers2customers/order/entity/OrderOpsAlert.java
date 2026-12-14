package com.farmers2customers.order.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Exactly-once record that an order-operations automation fired for an order
 * (new-order outlet alert, acknowledgement SLA, preparation SLA). The unique
 * (order_id, kind) constraint is the idempotency key — scheduler retries and
 * concurrent workers cannot double-alert.
 */
@Entity
@Table(name = "order_ops_alerts")
public class OrderOpsAlert {

    public static final String KIND_NEW_ORDER = "NEW_ORDER";
    public static final String KIND_ACK_SLA = "ACK_SLA";
    public static final String KIND_PREP_SLA = "PREP_SLA";
    public static final String KIND_DELIVERY_DELAY = "DELIVERY_DELAY";
    public static final String KIND_DELIVERY_FAILED = "DELIVERY_FAILED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(nullable = false, length = 30)
    private String kind;

    @Column(length = 500)
    private String detail;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OrderOpsAlert() {}

    public static OrderOpsAlert of(Long orderId, Long storeId, String kind, String detail) {
        OrderOpsAlert a = new OrderOpsAlert();
        a.orderId = orderId;
        a.storeId = storeId;
        a.kind = kind;
        a.detail = detail;
        return a;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public Long getStoreId() { return storeId; }
    public String getKind() { return kind; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
}
