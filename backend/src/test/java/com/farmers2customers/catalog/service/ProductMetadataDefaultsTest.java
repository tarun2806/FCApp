package com.farmers2customers.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.farmers2customers.catalog.entity.Category;
import com.farmers2customers.catalog.entity.Product;

class ProductMetadataDefaultsTest {

    @Test
    void doesNotFabricateUnverifiedOriginDietaryShelfLifeOrDescription() {
        Product p = Product.create("FRU-001", "apple", "Apple Imported", 1L, "KG");
        Category c = Category.create("Fruits", "fruits");

        assertNull(ProductMetadataDefaults.originCountry(p));
        assertNull(ProductMetadataDefaults.dietaryPreference(p, c));
        assertNull(ProductMetadataDefaults.shelfLife(p, c));
        assertNull(ProductMetadataDefaults.storageType(p, c));
        assertNull(ProductMetadataDefaults.description(p, c));
        assertTrue(ProductMetadataDefaults.highlights(p, c, Map.of()).isEmpty());

        // Category-level handling guidance is still available
        assertNotNull(ProductMetadataDefaults.storageInstructions(p, c));
        assertNotNull(ProductMetadataDefaults.usageInstructions(p, c));
        assertEquals("Fruits", ProductMetadataDefaults.productType(p, c));
    }

    @Test
    void preservesExplicitVerifiedMetadata() {
        Product p = Product.create("FRU-010", "orange-nagpur", "Orange Nagpur", 1L, "KG");
        p.setOriginCountry("India");
        p.setDietaryPreference("Veg");
        p.setShelfLife("5 days");
        p.setStorageType("Cool & Dry");
        p.setDescription("Nagpur mandarins");

        Category c = Category.create("Citrus Fruits", "citrus-fruits");

        assertEquals("India", ProductMetadataDefaults.originCountry(p));
        assertEquals("Veg", ProductMetadataDefaults.dietaryPreference(p, c));
        assertEquals("5 days", ProductMetadataDefaults.shelfLife(p, c));
        assertEquals("Cool & Dry", ProductMetadataDefaults.storageType(p, c));
        assertEquals("Nagpur mandarins", ProductMetadataDefaults.description(p, c));
        assertEquals(Map.of("goodFor", "Vitamin C"),
                ProductMetadataDefaults.highlights(p, c, Map.of("goodFor", "Vitamin C")));
    }
}
