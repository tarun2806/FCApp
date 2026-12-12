package com.farmers2customers.catalog.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.farmers2customers.catalog.entity.Category;
import com.farmers2customers.catalog.entity.Product;

/**
 * Separates verified product-specific metadata from safe category-level
 * handling guidance. Never fabricates origin, dietary classification, shelf life,
 * harvest dates, brand names, FSSAI numbers, or delivery promises.
 */
final class ProductMetadataDefaults {

    private ProductMetadataDefaults() {}

    static String productType(Product p, Category c) {
        if (hasText(p.getProductType())) return p.getProductType();
        return c != null ? c.getName() : null;
    }

    static String originCountry(Product p) {
        return hasText(p.getOriginCountry()) ? p.getOriginCountry() : null;
    }

    static String dietaryPreference(Product p, Category c) {
        return hasText(p.getDietaryPreference()) ? p.getDietaryPreference() : null;
    }

    static String shelfLife(Product p, Category c) {
        return hasText(p.getShelfLife()) ? p.getShelfLife() : null;
    }

    static String storageType(Product p, Category c) {
        return hasText(p.getStorageType()) ? p.getStorageType() : null;
    }

    static String storageInstructions(Product p, Category c) {
        if (hasText(p.getStorageInstructions())) return p.getStorageInstructions();
        String cat = categoryKey(c);
        return switch (cat) {
            case "leafy" -> "Keep unwashed leaves wrapped in a breathable cloth or paper towel inside the refrigerator crisper.";
            case "sprouts" -> "Store refrigerated in a covered container and rinse well before cooking or eating.";
            case "flowers" -> "Keep in a cool spot away from direct sunlight; mist lightly or place stems in fresh water.";
            case "fruits" -> "Store ripe fruits in the refrigerator; keep unripe fruits at room temperature away from direct sunlight.";
            case "vegetables" -> "Store in a cool, dry, well-ventilated place or in the refrigerator vegetable drawer.";
            case "dairy" -> "Keep refrigerated at all times and consume before the date printed on the pack.";
            case "masala" -> "Store in an airtight container in a cool, dry place away from moisture and sunlight.";
            default -> null;
        };
    }

    static String usageInstructions(Product p, Category c) {
        if (hasText(p.getUsageInstructions())) return p.getUsageInstructions();
        String cat = categoryKey(c);
        return switch (cat) {
            case "fruits" -> "Wash thoroughly under running water before slicing or eating.";
            case "vegetables" -> "Rinse well before peeling, chopping, or cooking.";
            case "leafy" -> "Trim stems, rinse thoroughly in clean water, and pat dry before use.";
            case "sprouts" -> "Rinse thoroughly before steaming, sautéing, or adding to dishes.";
            case "flowers" -> "Suitable for daily pooja, garlands, and home décor.";
            case "masala" -> "Use as a seasoning or spice blend during cooking.";
            default -> null;
        };
    }

    static String description(Product p, Category c) {
        return hasText(p.getDescription()) ? p.getDescription() : null;
    }

    static Map<String, String> highlights(Product p, Category c, Map<String, String> explicit) {
        if (explicit == null || explicit.isEmpty()) {
            return Map.of();
        }
        return new LinkedHashMap<>(explicit);
    }

    private static String categoryKey(Category c) {
        if (c == null) return "";
        String s = ((c.getSlug() != null ? c.getSlug() : "") + " " + (c.getName() != null ? c.getName() : "")).toLowerCase();
        if (s.contains("leafy")) return "leafy";
        if (s.contains("sprout")) return "sprouts";
        if (s.contains("flower")) return "flowers";
        if (s.contains("dairy")) return "dairy";
        if (s.contains("masala") || s.contains("spice")) return "masala";
        if (s.contains("fruit") || s.contains("citrus") || s.contains("seasonal") || s.contains("exotic")) return "fruits";
        if (s.contains("veg") || s.contains("gourd") || s.contains("root") || s.contains("maize") || s.contains("mushroom") || s.contains("bean")) return "vegetables";
        return "";
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
