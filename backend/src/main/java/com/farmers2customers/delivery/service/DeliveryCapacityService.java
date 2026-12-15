package com.farmers2customers.delivery.service;

import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.delivery.entity.DeliveryProvider;
import com.farmers2customers.delivery.repository.DeliveryBookingRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;

import tools.jackson.databind.ObjectMapper;

/**
 * DEL-30 — transactional delivery-capacity guards.
 *
 * <p>Three independent caps, all evaluated inside the booking transaction so
 * a capacity check and the booking write cannot race:</p>
 *
 * <ul>
 *   <li><b>Outlet concurrency</b> — store setting {@code delivery_max_concurrent}
 *   (store-scoped, global fallback) caps live bookings per pickup outlet.</li>
 *   <li><b>Provider concurrency</b> — {@code maxConcurrent} inside the
 *   provider's non-secret {@code config_json} caps live bookings per carrier.</li>
 *   <li><b>Slot volume</b> — {@code delivery_slots.capacity} is enforced at
 *   checkout against non-terminal orders for that slot (see
 *   {@code CheckoutService}).</li>
 * </ul>
 *
 * <p>"Live" means a booking still consuming capacity: PENDING, BOOKED,
 * ASSIGNED, OUT_FOR_DELIVERY, RIDER_ASSIGNED. Terminal states
 * (DELIVERED/CANCELLED/FAILED) free the slot immediately.</p>
 */
@Service
@Transactional(readOnly = true)
public class DeliveryCapacityService {

    /** Booking statuses that still consume delivery capacity. */
    public static final Set<String> LIVE_BOOKING_STATUSES = Set.of(
            "PENDING", "BOOKED", "ASSIGNED", "OUT_FOR_DELIVERY", "RIDER_ASSIGNED");

    private static final String STORE_CAPACITY_KEY = "delivery_max_concurrent";

    private final DeliveryBookingRepository bookingRepository;
    private final StoreSettingRepository settingRepository;
    private final ObjectMapper objectMapper;

    public DeliveryCapacityService(DeliveryBookingRepository bookingRepository,
                                   StoreSettingRepository settingRepository,
                                   ObjectMapper objectMapper) {
        this.bookingRepository = bookingRepository;
        this.settingRepository = settingRepository;
        this.objectMapper = objectMapper;
    }

    /** True when the outlet already has its configured maximum live bookings. */
    public boolean storeAtCapacity(Long storeId) {
        Integer limit = settingInt(storeId, STORE_CAPACITY_KEY);
        if (limit == null || limit <= 0) {
            return false;
        }
        return bookingRepository
                .countByPickupStoreIdAndStatusIn(storeId, LIVE_BOOKING_STATUSES) >= limit;
    }

    /** True when the provider already has its configured maximum live bookings. */
    public boolean providerAtCapacity(DeliveryProvider provider) {
        Integer max = configInt(provider, "maxConcurrent");
        if (max == null || max <= 0) {
            return false;
        }
        return bookingRepository
                .countByProviderIdAndStatusIn(provider.getId(), LIVE_BOOKING_STATUSES) >= max;
    }

    private Integer settingInt(Long storeId, String key) {
        return settingRepository.findByStoreIdAndSettingKey(storeId, key)
                .or(() -> settingRepository.findByStoreIdIsNullAndSettingKey(key))
                .map(s -> parseInt(s.getSettingValue()))
                .orElse(null);
    }

    private Integer configInt(DeliveryProvider p, String key) {
        String json = p.getConfigJson();
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            Map<?, ?> config = objectMapper.readValue(json, Map.class);
            Object v = config.get(key);
            return v instanceof Number n ? n.intValue() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static Integer parseInt(String v) {
        try {
            return Integer.valueOf(v.trim());
        } catch (Exception e) {
            return null;
        }
    }
}
