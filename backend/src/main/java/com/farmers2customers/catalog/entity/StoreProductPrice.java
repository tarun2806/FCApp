package com.farmers2customers.catalog.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "store_product_prices")
public class StoreProductPrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "variant_id")
    private Long variantId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "compare_at", precision = 12, scale = 2)
    private BigDecimal compareAt;

    /** Outlet purchase cost — optional, admin-entered, never auto-derived. */
    @Column(name = "cost_price", precision = 12, scale = 2)
    private BigDecimal costPrice;

    /** Competitor/reference price for margin comparison — optional. */
    @Column(name = "competitor_price", precision = 12, scale = 2)
    private BigDecimal competitorPrice;

    /** True while the price is a provisional estimate pending business verification. */
    @Column(name = "is_provisional", nullable = false)
    private boolean provisional = false;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StoreProductPrice() {}

    public static StoreProductPrice of(Long storeId, Long productId, Long variantId,
                                       BigDecimal price, BigDecimal compareAt, LocalDate from, LocalDate to) {
        return of(storeId, productId, variantId, price, compareAt, null, null, from, to);
    }

    public static StoreProductPrice of(Long storeId, Long productId, Long variantId,
                                       BigDecimal price, BigDecimal compareAt,
                                       BigDecimal costPrice, BigDecimal competitorPrice,
                                       LocalDate from, LocalDate to) {
        StoreProductPrice p = new StoreProductPrice();
        p.storeId = storeId;
        p.productId = productId;
        p.variantId = variantId;
        p.price = price;
        p.compareAt = compareAt;
        p.costPrice = costPrice;
        p.competitorPrice = competitorPrice;
        p.effectiveFrom = from;
        p.effectiveTo = to;
        return p;
    }

    /** Close this price row's effective window (in-place update). */
    public void close(LocalDate to) {
        this.effectiveTo = to;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public BigDecimal getPrice() { return price; }
    public BigDecimal getCompareAt() { return compareAt; }
    public BigDecimal getCostPrice() { return costPrice; }
    public BigDecimal getCompetitorPrice() { return competitorPrice; }
    public boolean isProvisional() { return provisional; }
    public void setProvisional(boolean v) { provisional = v; }
    public String getCurrency() { return currency; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
