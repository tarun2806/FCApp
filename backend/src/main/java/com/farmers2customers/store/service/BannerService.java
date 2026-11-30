package com.farmers2customers.store.service;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.farmers2customers.store.dto.BannerDto;

/** Serves configured homepage banners (brand_settings.home_banners JSON). */
@Service
@Transactional(readOnly = true)
public class BannerService {

    private final BrandService brandService;
    private final ObjectMapper objectMapper;

    public BannerService(BrandService brandService, ObjectMapper objectMapper) {
        this.brandService = brandService;
        this.objectMapper = objectMapper;
    }

    public List<BannerDto> getBanners() {
        String json = brandService.get(BrandService.KEY_HOME_BANNERS);
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<BannerDto> all = objectMapper.readValue(json, new TypeReference<>() {});
            return all.stream()
                    .filter(b -> b != null && !Boolean.FALSE.equals(b.active()))
                    .sorted(Comparator.comparing(b -> b.sortOrder() == null ? Integer.MAX_VALUE : b.sortOrder()))
                    .toList();
        } catch (Exception e) {
            return List.of();
        }
    }
}
