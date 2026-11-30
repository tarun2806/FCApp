package com.farmers2customers.order.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Immutable price/name snapshot of one ordered line. */
@Entity
@Table(name = "order_items")
public class OrderItem {

    public enum Fulfilment { PENDING, PACKED, UNAVAILABLE, SUBSTITUTED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "variant_id")
    private Long variantId;

    @Column(name = "product_name", nullable = false, length = 200)
    private String productName;

    @Column(name = "variant_name", length = 150)
    private String variantName;

    @Column(nullable = false, length = 100)
    private String sku;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity;

    @Column(name = "line_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineTotal;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "tax_rate", precision = 5, scale = 2)
    private BigDecimal taxRate;

    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "packed_quantity", precision = 12, scale = 3)
    private BigDecimal packedQuantity;

    @Column(name = "fulfilment_status", nullable = false, length = 20)
    private String fulfilmentStatus = Fulfilment.PENDING.name();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OrderItem() {}

    public static OrderItem snapshot(Long orderId, Long productId, Long variantId,
                                     String productName, String variantName, String sku,
                                     BigDecimal unitPrice, BigDecimal quantity, BigDecimal lineTotal,
                                     BigDecimal taxRate, BigDecimal taxAmount) {
        OrderItem i = new OrderItem();
        i.orderId = orderId;
        i.productId = productId;
        i.variantId = variantId;
        i.productName = productName;
        i.variantName = variantName;
        i.sku = sku;
        i.unitPrice = unitPrice;
        i.quantity = quantity;
        i.lineTotal = lineTotal;
        i.taxRate = taxRate;
        i.taxAmount = taxAmount;
        return i;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public String getProductName() { return productName; }
    public String getVariantName() { return variantName; }
    public String getSku() { return sku; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getLineTotal() { return lineTotal; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal v) { discountAmount = v; }
    public BigDecimal getTaxRate() { return taxRate; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getPackedQuantity() { return packedQuantity; }
    public void setPackedQuantity(BigDecimal v) { packedQuantity = v; }
    public String getFulfilmentStatus() { return fulfilmentStatus; }
    public void setFulfilmentStatus(String v) { fulfilmentStatus = v; }
    public Instant getCreatedAt() { return createdAt; }
}
