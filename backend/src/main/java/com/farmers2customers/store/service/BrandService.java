package com.farmers2customers.store.service;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.store.dto.BrandConfigDto;
import com.farmers2customers.store.entity.BrandSetting;
import com.farmers2customers.store.repository.BrandSettingRepository;

@Service
@Transactional(readOnly = true)
public class BrandService {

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
    public static final String KEY_FSSAI = "fssai_number";
    public static final String KEY_REGISTERED_ADDRESS = "registered_address";
    public static final String KEY_INVOICE_PREFIX = "invoice_prefix";
    public static final String KEY_HOME_BANNERS = "home_banners";

    private final BrandSettingRepository repository;

    public BrandService(BrandSettingRepository repository) {
        this.repository = repository;
    }

    public Map<String, String> getAll() {
        Map<String, String> out = new LinkedHashMap<>();
        repository.findAll().forEach(s -> out.put(s.getSettingKey(), s.getSettingValue()));
        return out;
    }

    public String get(String key) {
        return repository.findBySettingKey(key).map(BrandSetting::getSettingValue).orElse(null);
    }

    @Transactional
    public Map<String, String> update(Map<String, String> values) {
        values.forEach((k, v) -> {
            if (v == null) {
                return;
            }
            repository.findBySettingKey(k).ifPresentOrElse(
                    s -> { s.setSettingValue(v); repository.save(s); },
                    () -> repository.save(BrandSetting.of(k, v)));
        });
        return getAll();
    }

    public BrandConfigDto publicConfig() {
        return BrandConfigDto.from(getAll());
    }

    public BrandConfigDto adminConfig() {
        return BrandConfigDto.from(getAll());
    }

    @Transactional
    public BrandConfigDto update(BrandConfigDto input) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(KEY_BRAND_NAME, input.brandName());
        values.put(KEY_TAGLINE, input.tagline());
        values.put(KEY_LOGO_URL, input.logoUrl());
        values.put(KEY_APP_ICON_URL, input.appIconUrl());
        values.put(KEY_PRIMARY_COLOR, input.primaryColor());
        values.put(KEY_SECONDARY_COLOR, input.secondaryColor());
        values.put(KEY_SUPPORT_PHONE, input.supportPhone());
        values.put(KEY_SUPPORT_EMAIL, input.supportEmail());
        values.put(KEY_WEBSITE_URL, input.websiteUrl());
        values.put(KEY_META_TITLE, input.metaTitle());
        values.put(KEY_META_DESCRIPTION, input.metaDescription());
        values.put(KEY_LEGAL_NAME, input.legalName());
        values.put(KEY_GSTIN, input.gstin());
        values.put(KEY_FSSAI, input.fssaiNumber());
        values.put(KEY_REGISTERED_ADDRESS, input.registeredAddress());
        values.put(KEY_INVOICE_PREFIX, input.invoicePrefix());
        return BrandConfigDto.from(update(values));
    }
}
