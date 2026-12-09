package com.farmers2customers.store.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.store.dto.StoreConfigDto;
import com.farmers2customers.store.dto.StorePublicDto;
import com.farmers2customers.store.service.StoreManagementService;

/**
 * Public outlet reads (contract §stores). permitAll in SecurityConfig.
 * Optional lat/lng params add a distanceKm field to each response.
 */
@RestController
@RequestMapping("/api/v1/stores")
public class StorePublicController {

    private final StoreManagementService storeService;

    public StorePublicController(StoreManagementService storeService) {
        this.storeService = storeService;
    }

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) BigDecimal lat,
                                    @RequestParam(required = false) BigDecimal lng) {
        List<StorePublicDto> stores = storeService.listPublic(lat, lng);
        return Map.of("content", stores);
    }

    @GetMapping("/{id}")
    public StorePublicDto get(@PathVariable Long id,
                              @RequestParam(required = false) BigDecimal lat,
                              @RequestParam(required = false) BigDecimal lng) {
        return storeService.getPublic(id, lat, lng);
    }

    /** Public commerce config: delivery fee + free-delivery threshold. */
    @GetMapping("/{id}/config")
    public StoreConfigDto config(@PathVariable Long id) {
        return storeService.publicConfig(id);
    }
}
