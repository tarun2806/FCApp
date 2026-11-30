package com.farmers2customers.suggestion.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "product_suggestions")
public class ProductSuggestion {

    public static final java.util.Set<String> CATEGORIES = java.util.Set.of(
            "VEGETABLES", "FRUITS", "FLOWERS", "SPROUTS", "MASALA_ITEMS", "OTHER");
    public static final java.util.Set<String> STATUSES = java.util.Set.of(
            "PENDING", "IN_REVIEW", "ACCEPTED", "REJECTED");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "product_name", nullable = false, length = 200)
    private String productName;

    @Column(nullable = false, length = 40)
    private String category = "OTHER";

    @Column(length = 100)
    private String brand;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "admin_note", length = 500)
    private String adminNote;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(nullable = false)
    private Long version = 0L;

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getProductName() { return productName; }
    public String getCategory() { return category; }
    public String getBrand() { return brand; }
    public String getDescription() { return description; }
    public String getStatus() { return status; }
    public String getAdminNote() { return adminNote; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setUserId(Long v) { userId = v; }
    public void setProductName(String v) { productName = v; }
    public void setCategory(String v) { category = v; }
    public void setBrand(String v) { brand = v; }
    public void setDescription(String v) { description = v; }
    public void setStatus(String v) { status = v; }
    public void setAdminNote(String v) { adminNote = v; }

    public static ProductSuggestion of(Long userId, String name, String category,
                                       String brand, String description) {
        ProductSuggestion s = new ProductSuggestion();
        s.userId = userId;
        s.productName = name;
        s.category = category;
        s.brand = brand;
        s.description = description;
        return s;
    }
}
