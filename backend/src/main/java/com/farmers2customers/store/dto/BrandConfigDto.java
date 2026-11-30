package com.farmers2customers.store.dto;

import java.util.Map;

/**
 * Public + admin brand/business identity (contract §/brand, §/admin/brand).
 * Backed by the brand_settings key/value table; {@link #from(Map)} reads the
 * persisted setting keys (kept as literals here — they mirror the key
 * constants exposed by BrandService).
 */
public record BrandConfigDto(
        String brandName,
        String tagline,
        String logoUrl,
        String appIconUrl,
        String primaryColor,
        String secondaryColor,
        String supportPhone,
        String supportEmail,
        String websiteUrl,
        String metaTitle,
        String metaDescription,
        String legalName,
        String gstin,
        String fssaiNumber,
        String registeredAddress,
        String invoicePrefix) {

    // brand_settings.setting_key values (mirror BrandService constants)
    public static final String KEY_BRAND_NAME = "brand_name";
    public static final String KEY_TAGLINE = "tagline";
    public static final String KEY_LOGO_URL = "logo_url";
    public static final String KEY_APP_ICON_URL = "app_icon_url";
    public static final String KEY_PRIMARY_COLOR = "primary_color";
    public static final String KEY_SECONDARY_COLOR = "secondary_color";
    public static final String KEY_SUPPORT_PHONE = "support_phone";
    public static final String KEY_SUPPORT_EMAIL = "support_email";
    public static final String KEY_WEBSITE_URL = "website_url";
    public static final String KEY_META_TITLE = "meta_title";
    public static final String KEY_META_DESCRIPTION = "meta_description";
    public static final String KEY_LEGAL_NAME = "legal_name";
    public static final String KEY_GSTIN = "gstin";
    public static final String KEY_FSSAI_NUMBER = "fssai_number";
    public static final String KEY_REGISTERED_ADDRESS = "registered_address";
    public static final String KEY_INVOICE_PREFIX = "invoice_prefix";

    public static BrandConfigDto from(Map<String, String> settings) {
        return new BrandConfigDto(
                settings.get(KEY_BRAND_NAME),
                settings.get(KEY_TAGLINE),
                settings.get(KEY_LOGO_URL),
                settings.get(KEY_APP_ICON_URL),
                settings.get(KEY_PRIMARY_COLOR),
                settings.get(KEY_SECONDARY_COLOR),
                settings.get(KEY_SUPPORT_PHONE),
                settings.get(KEY_SUPPORT_EMAIL),
                settings.get(KEY_WEBSITE_URL),
                settings.get(KEY_META_TITLE),
                settings.get(KEY_META_DESCRIPTION),
                settings.get(KEY_LEGAL_NAME),
                settings.get(KEY_GSTIN),
                settings.get(KEY_FSSAI_NUMBER),
                settings.get(KEY_REGISTERED_ADDRESS),
                settings.get(KEY_INVOICE_PREFIX));
    }
}
