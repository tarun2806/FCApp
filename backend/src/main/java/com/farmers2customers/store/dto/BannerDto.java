package com.farmers2customers.store.dto;

/** Homepage banner entry stored as JSON in brand_settings.home_banners. */
public record BannerDto(
        String id,
        String title,
        String subtitle,
        String imageUrl,
        String linkUrl,
        String ctaText,
        Integer sortOrder,
        Boolean active) {
}
