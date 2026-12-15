package com.farmers2customers.notification.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Exactly-once record that a customer-engagement automation fired
 * (CRM-41 abandoned cart, CRM-42 reorder). dedupe_key is the idempotency
 * key — scheduler retries cannot double-send.
 */
@Entity
@Table(name = "crm_touches")
public class CrmTouch {

    public static final String KIND_CART_ABANDON = "CART_ABANDON";
    public static final String KIND_REORDER = "REORDER";
    public static final String KIND_WELCOME = "WELCOME";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "dedupe_key", nullable = false, unique = true, length = 160)
    private String dedupeKey;

    @Column(nullable = false, length = 40)
    private String kind;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "cart_id")
    private Long cartId;

    @Column(name = "store_id")
    private Long storeId;

    @Column(length = 500)
    private String detail;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected CrmTouch() {}

    public static CrmTouch of(String kind, String dedupeKey, Long userId,
                              Long cartId, Long storeId, String detail) {
        CrmTouch t = new CrmTouch();
        t.kind = kind;
        t.dedupeKey = dedupeKey;
        t.userId = userId;
        t.cartId = cartId;
        t.storeId = storeId;
        t.detail = detail;
        return t;
    }

    public Long getId() { return id; }
    public String getKind() { return kind; }
    public Long getUserId() { return userId; }
    public Long getCartId() { return cartId; }
    public Long getStoreId() { return storeId; }
}
