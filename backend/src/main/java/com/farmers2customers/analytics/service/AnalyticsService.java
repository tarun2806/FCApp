package com.farmers2customers.analytics.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.StoreInventoryRepository;
import com.farmers2customers.catalog.repository.StoreProductRepository;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.store.service.OutletScopeService;
import com.farmers2customers.user.entity.UserType;
import com.farmers2customers.user.repository.UserRepository;

/** Read-only reporting aggregates. All figures come from live tables — nothing estimated. */
@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private final OrderRepository orderRepository;
    private final StoreInventoryRepository inventoryRepository;
    private final StoreProductRepository storeProductRepository;
    private final OutletScopeService outletScope;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;

    public AnalyticsService(OrderRepository orderRepository,
                            StoreInventoryRepository inventoryRepository,
                            StoreProductRepository storeProductRepository,
                            OutletScopeService outletScope,
                            UserRepository userRepository,
                            ProductRepository productRepository) {
        this.orderRepository = orderRepository;
        this.inventoryRepository = inventoryRepository;
        this.storeProductRepository = storeProductRepository;
        this.outletScope = outletScope;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
    }

    /** Roles with unrestricted cross-outlet reporting access. */
    private static final Set<String> ALL_OUTLET =
            Set.of("SUPER_ADMIN", "BUSINESS_OWNER", "FINANCE_STAFF");

    /** Resolve which store ids the caller may see; null = unrestricted. */
    private java.util.Collection<Long> visibleStores(Long userId, Set<String> roles, Long storeId) {
        boolean allOutlet = roles != null && roles.stream().anyMatch(ALL_OUTLET::contains);
        if (storeId != null) {
            if (!allOutlet && !outletScope.hasAccess(userId, roles, storeId)) {
                throw ApiException.forbidden(ErrorCode.FORBIDDEN, "No access to this outlet");
            }
            return List.of(storeId);
        }
        if (allOutlet) return null;
        List<Long> ids = outletScope.storeIdsForUser(userId, roles);
        return ids.isEmpty() ? List.of(-1L) : ids;
    }

    private static Instant startOf(LocalDate d) { return d.atStartOfDay(ZONE).toInstant(); }
    private static Instant endOf(LocalDate d) { return d.plusDays(1).atStartOfDay(ZONE).toInstant(); }

    public Map<String, Object> sales(Long userId, Set<String> roles, Long storeId,
                                     LocalDate from, LocalDate to) {
        java.util.Collection<Long> storeIds = visibleStores(userId, roles, storeId);
        Instant f = startOf(from), t = endOf(to);
        List<Object[]> rows = orderRepository.salesAggregate(storeIds, f, t);

        List<Map<String, Object>> perStore = new ArrayList<>();
        BigDecimal sub = BigDecimal.ZERO, disc = BigDecimal.ZERO, fee = BigDecimal.ZERO,
                tax = BigDecimal.ZERO, gross = BigDecimal.ZERO;
        long orderCount = 0;
        for (Object[] r : rows) {
            BigDecimal s = bd(r[2]), d = bd(r[3]), fe = bd(r[4]), ta = bd(r[5]), g = bd(r[6]);
            long cnt = ((Number) r[1]).longValue();
            Map<String, Object> m = new HashMap<>();
            m.put("storeId", r[0]);
            m.put("orderCount", cnt);
            m.put("subtotal", s);
            m.put("discountAmount", d);
            m.put("deliveryFeeCollected", fe);
            m.put("taxAmount", ta);
            m.put("grossSales", g);
            m.put("averageOrderValue", cnt == 0 ? BigDecimal.ZERO
                    : g.divide(BigDecimal.valueOf(cnt), 2, RoundingMode.HALF_UP));
            perStore.add(m);
            sub = sub.add(s); disc = disc.add(d); fee = fee.add(fe);
            tax = tax.add(ta); gross = gross.add(g); orderCount += cnt;
        }
        Map<String, Object> combined = new HashMap<>();
        combined.put("storeId", storeId);
        combined.put("orderCount", orderCount);
        combined.put("subtotal", sub);
        combined.put("discountAmount", disc);
        combined.put("deliveryFeeCollected", fee);
        combined.put("taxAmount", tax);
        combined.put("grossSales", gross);
        combined.put("averageOrderValue", orderCount == 0 ? BigDecimal.ZERO
                : gross.divide(BigDecimal.valueOf(orderCount), 2, RoundingMode.HALF_UP));

        Map<String, Object> out = new HashMap<>();
        out.put("from", from.toString());
        out.put("to", to.toString());
        out.put("combined", combined);
        out.put("byStore", perStore);
        out.put("totalCustomers", userRepository.countByUserType(UserType.CUSTOMER));
        out.put("totalProducts", productRepository.count());
        return out;
    }

    public Map<String, Object> dailyRevenue(Long userId, Set<String> roles, Long storeId,
                                            LocalDate from, LocalDate to) {
        return revenueSeries(userId, roles, storeId, from, to, "DAILY");
    }

    public Map<String, Object> revenueSeries(Long userId, Set<String> roles, Long storeId,
                                             LocalDate from, LocalDate to, String granularity) {
        if (to.isBefore(from)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "'to' date must be on or after 'from'");
        }
        String gran = granularity == null || granularity.isBlank() ? "DAILY" : granularity.trim().toUpperCase();
        java.util.Collection<Long> storeIds = visibleStores(userId, roles, storeId);
        List<Object[]> rows = orderRepository.placedAmounts(storeIds, startOf(from), endOf(to));

        Map<String, BigDecimal> revByBucket = new LinkedHashMap<>();
        Map<String, Long> countByBucket = new LinkedHashMap<>();
        if ("DAILY".equals(gran)) {
            int count = 0;
            for (LocalDate d = from; !d.isAfter(to) && count < 62; d = d.plusDays(1), count++) {
                revByBucket.put(d.toString(), BigDecimal.ZERO);
                countByBucket.put(d.toString(), 0L);
            }
            for (Object[] r : rows) {
                Instant placedAt = (Instant) r[0];
                if (placedAt == null) continue;
                String key = placedAt.atZone(ZONE).toLocalDate().toString();
                if (revByBucket.containsKey(key)) {
                    revByBucket.merge(key, bd(r[1]), BigDecimal::add);
                    countByBucket.merge(key, 1L, Long::sum);
                }
            }
        } else {
            for (Object[] r : rows) {
                Instant placedAt = (Instant) r[0];
                if (placedAt == null) continue;
                LocalDate day = placedAt.atZone(ZONE).toLocalDate();
                String key = bucketKey(day, gran);
                revByBucket.merge(key, bd(r[1]), BigDecimal::add);
                countByBucket.merge(key, 1L, Long::sum);
            }
        }

        List<Map<String, Object>> days = new ArrayList<>();
        for (String key : revByBucket.keySet()) {
            Map<String, Object> entry = new HashMap<>();
            entry.put("date", key);
            entry.put("revenue", revByBucket.getOrDefault(key, BigDecimal.ZERO));
            entry.put("orderCount", countByBucket.getOrDefault(key, 0L));
            days.add(entry);
        }

        Map<String, Object> out = new HashMap<>();
        out.put("from", from.toString());
        out.put("to", to.toString());
        out.put("granularity", gran);
        out.put("days", days);
        return out;
    }

    private static String bucketKey(LocalDate day, String gran) {
        return switch (gran) {
            case "WEEKLY" -> {
                LocalDate monday = day.with(WeekFields.ISO.dayOfWeek(), 1);
                yield monday.toString();
            }
            case "MONTHLY" -> day.getYear() + "-" + String.format("%02d", day.getMonthValue());
            case "YEARLY" -> String.valueOf(day.getYear());
            default -> day.toString();
        };
    }

    public Map<String, Object> inventory(Long userId, Set<String> roles, Long storeId) {
        java.util.Collection<Long> storeIds = visibleStores(userId, roles, storeId);
        List<Object[]> stock = inventoryRepository.stockAggregate(storeIds);
        Map<Long, Long> offered = new HashMap<>();
        for (Object[] r : storeProductRepository.offeredCounts(storeIds)) {
            offered.put(((Number) r[0]).longValue(), ((Number) r[1]).longValue());
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Object[] r : stock) {
            Long sid = ((Number) r[0]).longValue();
            Map<String, Object> m = new HashMap<>();
            m.put("storeId", sid);
            m.put("offeredSkus", offered.getOrDefault(sid, 0L));
            m.put("trackedSkus", ((Number) r[1]).longValue());
            m.put("unitsOnHand", bd(r[2]));
            m.put("unitsReserved", bd(r[3]));
            m.put("outOfStockSkus", ((Number) r[4]).longValue());
            m.put("lowStockSkus", ((Number) r[5]).longValue());
            rows.add(m);
        }
        // Stores with offers but no inventory rows still deserve a row.
        for (Map.Entry<Long, Long> e : offered.entrySet()) {
            boolean present = rows.stream().anyMatch(r -> e.getKey().equals(r.get("storeId")));
            if (!present) {
                Map<String, Object> m = new HashMap<>();
                m.put("storeId", e.getKey());
                m.put("offeredSkus", e.getValue());
                m.put("trackedSkus", 0L);
                m.put("unitsOnHand", BigDecimal.ZERO);
                m.put("unitsReserved", BigDecimal.ZERO);
                m.put("outOfStockSkus", 0L);
                m.put("lowStockSkus", 0L);
                rows.add(m);
            }
        }
        Map<String, Object> out = new HashMap<>();
        out.put("storeId", storeId);
        out.put("stores", rows);
        return out;
    }

    public Map<String, Object> orders(Long userId, Set<String> roles, Long storeId,
                                      LocalDate from, LocalDate to) {
        java.util.Collection<Long> storeIds = visibleStores(userId, roles, storeId);
        Instant f = startOf(from), t = endOf(to);
        Map<String, Long> byStatus = new HashMap<>();
        long total = 0;
        for (Object[] r : orderRepository.statusCounts(storeIds, f, t)) {
            long c = ((Number) r[1]).longValue();
            byStatus.put((String) r[0], c);
            total += c;
        }
        long cancelled = byStatus.getOrDefault("CANCELLED", 0L)
                + byStatus.getOrDefault("FAILED", 0L);
        double cancelRate = total == 0 ? 0.0 : (cancelled * 100.0) / total;

        List<Order> delivered = orderRepository.deliveredInRange(storeIds, f, t);
        double avgMinutes = delivered.stream()
                .filter(o -> o.getDeliveredAt() != null)
                .mapToLong(o -> java.time.Duration.between(o.getPlacedAt(), o.getDeliveredAt()).toMinutes())
                .average().orElse(0.0);

        Map<String, Object> out = new HashMap<>();
        out.put("from", from.toString());
        out.put("to", to.toString());
        out.put("storeId", storeId);
        out.put("totalOrders", total);
        out.put("byStatus", byStatus);
        out.put("cancellationRatePercent", Math.round(cancelRate * 100.0) / 100.0);
        out.put("deliveredOrders", delivered.size());
        out.put("averageFulfilmentMinutes", Math.round(avgMinutes * 100.0) / 100.0);
        return out;
    }

    private static BigDecimal bd(Object o) {
        return o == null ? BigDecimal.ZERO : new BigDecimal(o.toString());
    }
}
