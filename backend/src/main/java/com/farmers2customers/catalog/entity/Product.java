package com.farmers2customers.catalog.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "category_id", nullable = false)
    private Long categoryId;

    @Column(name = "tax_class_id")
    private Long taxClassId;

    @Column(nullable = false, unique = true, length = 100)
    private String sku;

    @Column(unique = true, length = 200)
    private String slug;

    @Column(nullable = false, length = 200)
    private String name;

    /** Kannada display name — optional, source-data only (never machine-guessed). */
    @Column(name = "name_kn", length = 255)
    private String nameKn;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "base_unit", nullable = false, length = 30)
    private String baseUnit;

    @Column(name = "custom_unit_label", length = 50)
    private String customUnitLabel;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "is_featured", nullable = false)
    private boolean featured = false;

    /** true = stock tracked per variant; false = one shared pool (variantId NULL). */
    @Column(name = "track_by_variant", nullable = false)
    private boolean trackByVariant = false;

    @Column(name = "search_keywords", length = 500)
    private String searchKeywords;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Product() {}

    public static Product create(String sku, String slug, String name, Long categoryId, String baseUnit) {
        Product p = new Product();
        p.sku = sku;
        p.slug = slug;
        p.name = name;
        p.categoryId = categoryId;
        p.baseUnit = baseUnit;
        return p;
    }

    public Long getId() { return id; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long v) { categoryId = v; }
    public Long getTaxClassId() { return taxClassId; }
    public void setTaxClassId(Long v) { taxClassId = v; }
    public String getSku() { return sku; }
    public void setSku(String v) { sku = v; }
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public void setName(String v) { name = v; }
    public String getNameKn() { return nameKn; }
    public void setNameKn(String v) { nameKn = v; }
    public String getDescription() { return description; }
    public void setDescription(String v) { description = v; }
    public String getBaseUnit() { return baseUnit; }
    public void setBaseUnit(String v) { baseUnit = v; }
    public String getCustomUnitLabel() { return customUnitLabel; }
    public void setCustomUnitLabel(String v) { customUnitLabel = v; }
    public boolean isActive() { return active; }
    public void setActive(boolean v) { active = v; }
    public boolean isFeatured() { return featured; }
    public void setFeatured(boolean v) { featured = v; }
    public boolean isTrackByVariant() { return trackByVariant; }
    public void setTrackByVariant(boolean v) { trackByVariant = v; }
    public String getSearchKeywords() { return searchKeywords; }
    public void setSearchKeywords(String v) { searchKeywords = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
