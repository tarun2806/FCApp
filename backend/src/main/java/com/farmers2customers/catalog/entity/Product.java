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

    @Column(length = 120)
    private String brand;

    @Column(name = "product_type", length = 120)
    private String productType;

    @Column(name = "origin_country", length = 100)
    private String originCountry;

    @Column(name = "dietary_preference", length = 80)
    private String dietaryPreference;

    @Column(name = "shelf_life", length = 120)
    private String shelfLife;

    @Column(name = "storage_type", length = 120)
    private String storageType;

    @Column(name = "storage_instructions", columnDefinition = "TEXT")
    private String storageInstructions;

    @Column(name = "usage_instructions", columnDefinition = "TEXT")
    private String usageInstructions;

    @Column(columnDefinition = "TEXT")
    private String ingredients;

    @Column(name = "nutritional_info", columnDefinition = "TEXT")
    private String nutritionalInfo;

    @Column(name = "health_benefits", columnDefinition = "TEXT")
    private String healthBenefits;

    @Column(name = "highlights_json", columnDefinition = "JSON")
    private String highlightsJson;

    @Column(name = "badge_text", length = 60)
    private String badgeText;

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
    public String getBrand() { return brand; }
    public void setBrand(String v) { brand = v; }
    public String getProductType() { return productType; }
    public void setProductType(String v) { productType = v; }
    public String getOriginCountry() { return originCountry; }
    public void setOriginCountry(String v) { originCountry = v; }
    public String getDietaryPreference() { return dietaryPreference; }
    public void setDietaryPreference(String v) { dietaryPreference = v; }
    public String getShelfLife() { return shelfLife; }
    public void setShelfLife(String v) { shelfLife = v; }
    public String getStorageType() { return storageType; }
    public void setStorageType(String v) { storageType = v; }
    public String getStorageInstructions() { return storageInstructions; }
    public void setStorageInstructions(String v) { storageInstructions = v; }
    public String getUsageInstructions() { return usageInstructions; }
    public void setUsageInstructions(String v) { usageInstructions = v; }
    public String getIngredients() { return ingredients; }
    public void setIngredients(String v) { ingredients = v; }
    public String getNutritionalInfo() { return nutritionalInfo; }
    public void setNutritionalInfo(String v) { nutritionalInfo = v; }
    public String getHealthBenefits() { return healthBenefits; }
    public void setHealthBenefits(String v) { healthBenefits = v; }
    public String getHighlightsJson() { return highlightsJson; }
    public void setHighlightsJson(String v) { highlightsJson = v; }
    public String getBadgeText() { return badgeText; }
    public void setBadgeText(String v) { badgeText = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
