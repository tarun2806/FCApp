package com.farmers2customers.catalog.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.farmers2customers.catalog.entity.Category;
import com.farmers2customers.catalog.entity.Product;

/**
 * Provides safe, factual category-level fallback metadata when product-specific
 * columns are not yet populated. Never fabricates brand names, FSSAI numbers,
 * or medical claims.
 */
final class ProductMetadataDefaults {

    private ProductMetadataDefaults() {}

    static String productType(Product p, Category c) {
        if (hasText(p.getProductType())) return p.getProductType();
        return c != null ? c.getName() : null;
    }

    static String originCountry(Product p) {
        if (hasText(p.getOriginCountry())) return p.getOriginCountry();
        String name = p.getName() != null ? p.getName().toLowerCase() : "";
        return name.contains("imported") ? "Imported" : "India";
    }

    static String dietaryPreference(Product p, Category c) {
        if (hasText(p.getDietaryPreference())) return p.getDietaryPreference();
        String name = p.getName() != null ? p.getName().toLowerCase() : "";
        if (name.contains("egg")) return "Eggetarian";
        return "Veg";
    }

    static String shelfLife(Product p, Category c) {
        if (hasText(p.getShelfLife())) return p.getShelfLife();
        String cat = categoryKey(c);
        return switch (cat) {
            case "leafy", "flowers", "sprouts" -> "1–2 days";
            case "fruits", "vegetables" -> "3–5 days";
            case "dairy" -> "Check pack date";
            case "masala" -> "6–12 months";
            default -> null;
        };
    }

    static String storageType(Product p, Category c) {
        if (hasText(p.getStorageType())) return p.getStorageType();
        String cat = categoryKey(c);
        return switch (cat) {
            case "leafy", "sprouts", "dairy" -> "Refrigerated";
            case "flowers" -> "Cool & Moist";
            case "fruits", "vegetables" -> "Cool & Dry / Refrigerated";
            case "masala" -> "Cool & Dry (Airtight)";
            default -> null;
        };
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
            case "fruits" -> "Wash thoroughly under running water before slicing or eating fresh.";
            case "vegetables" -> "Rinse well before peeling, chopping, or cooking into curries, salads, and stir-fries.";
            case "leafy" -> "Trim stems, rinse thoroughly in clean water, and pat dry before cooking or garnishing.";
            case "sprouts" -> "Rinse thoroughly before steaming, sautéing, or adding to salads and bowls.";
            case "flowers" -> "Ideal for daily pooja, garlands, and home décor.";
            case "masala" -> "Use as a seasoning or spice blend during cooking for authentic aroma and flavour.";
            default -> null;
        };
    }

    static String description(Product p, Category c) {
        if (hasText(p.getDescription())) return p.getDescription();
        String name = p.getName() != null ? p.getName() : "Fresh produce";
        String cat = categoryKey(c);
        return switch (cat) {
            case "masala" -> name + " — cleaned and packed for everyday home cooking.";
            case "dairy" -> name + " — sourced fresh and kept chilled at your local outlet.";
            case "flowers" -> name + " — handpicked fresh for daily rituals and home use.";
            default -> name + " — handpicked daily and packed fresh at your local Farmers2Customers outlet.";
        };
    }

    static Map<String, String> highlights(Product p, Category c, Map<String, String> explicit) {
        Map<String, String> out = new LinkedHashMap<>();
        String cat = categoryKey(c);
        switch (cat) {
            case "fruits" -> {
                out.put("freshness", "Picked fresh & quality-checked");
                out.put("usage", "Eat fresh, juice, or blend");
            }
            case "vegetables" -> {
                out.put("freshness", "Farm-sourced daily harvest");
                out.put("usage", "Ideal for everyday cooking & salads");
            }
            case "leafy" -> {
                out.put("freshness", "Morning-harvested greens");
                out.put("usage", "Rinse before use");
            }
            case "sprouts" -> {
                out.put("freshness", "Hygienically packed fresh");
                out.put("usage", "Steam, sauté, or toss in salads");
            }
            case "flowers" -> {
                out.put("freshness", "Fresh morning blooms");
                out.put("usage", "Pooja, garlands & décor");
            }
            case "masala" -> {
                out.put("packagingType", "Sealed for aroma");
                out.put("usage", "Everyday Indian cooking");
            }
            case "dairy" -> {
                out.put("freshness", "Cold-chain maintained");
            }
            default -> {}
        }
        if (explicit != null) {
            out.putAll(explicit);
        }
        return out;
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
