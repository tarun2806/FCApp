package com.farmers2customers.support.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.service.OpsAlertService;
import com.farmers2customers.notification.service.StoreStaffNotifier;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.support.repository.SupportTicketRepository;

/**
 * OPS-48: daily outlet performance report. For each ACTIVE store, yesterday's
 * (IST) order counts by status, GMV, average delivered fulfilment time and
 * open support tickets are pushed to the outlet's staff. A per-store failure
 * raises a deduped {@code OUTLET_REPORT_FAILED} ops alert instead of aborting
 * the whole run.
 */
@Service
public class OutletReportService {

    private static final Logger log = LoggerFactory.getLogger(OutletReportService.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final StoreRepository storeRepository;
    private final OrderRepository orderRepository;
    private final SupportTicketRepository ticketRepository;
    private final StoreStaffNotifier staffNotifier;
    private final OpsAlertService opsAlertService;

    public OutletReportService(StoreRepository storeRepository,
                               OrderRepository orderRepository,
                               SupportTicketRepository ticketRepository,
                               StoreStaffNotifier staffNotifier,
                               OpsAlertService opsAlertService) {
        this.storeRepository = storeRepository;
        this.orderRepository = orderRepository;
        this.ticketRepository = ticketRepository;
        this.staffNotifier = staffNotifier;
        this.opsAlertService = opsAlertService;
    }

    /** Sends yesterday-IST reports for every ACTIVE store. Returns stores reported. */
    @Transactional
    public int sweepDailyOutletReports() {
        LocalDate yesterday = LocalDate.now(IST).minusDays(1);
        Instant from = yesterday.atStartOfDay(IST).toInstant();
        Instant to = from.plus(1, ChronoUnit.DAYS);
        int sent = 0;
        for (Store store : storeRepository.findAllByOrderByNameAsc()) {
            if (store.getStatus() != Store.Status.ACTIVE) {
                continue;
            }
            try {
                sendReport(store, yesterday, from, to);
                sent++;
            } catch (Exception e) {
                log.error("Daily outlet report failed for store {}: {}", store.getId(), e.getMessage());
                opsAlertService.raise(OpsAlert.KIND_OUTLET_REPORT_FAILED,
                        "outlet-report-fail-" + store.getId() + "-" + yesterday,
                        "Daily report generation failed for store " + store.getId()
                                + " (" + store.getCode() + "): " + e.getMessage());
            }
        }
        return sent;
    }

    private void sendReport(Store store, LocalDate day, Instant from, Instant to) {
        List<Long> scope = List.of(store.getId());
        Map<String, Long> byStatus = new HashMap<>();
        long total = 0;
        for (Object[] row : orderRepository.statusCounts(scope, from, to)) {
            long n = ((Number) row[1]).longValue();
            byStatus.put((String) row[0], n);
            total += n;
        }
        BigDecimal gmv = orderRepository.gmvBetween(store.getId(), from, to);
        long delivered = byStatus.getOrDefault("DELIVERED", 0L);
        long cancelled = byStatus.getOrDefault("CANCELLED", 0L)
                + byStatus.getOrDefault("FAILED", 0L);
        Double avgFulfilmentMin = averageFulfilment(store.getId(), from, to);
        long openTickets = ticketRepository.countOpenByScope(scope);

        StringBuilder body = new StringBuilder()
                .append("Orders: ").append(total)
                .append(" (delivered ").append(delivered)
                .append(", cancelled/failed ").append(cancelled).append(")\n")
                .append("GMV: ₹").append(gmv.setScale(0, RoundingMode.HALF_UP))
                .append("\nOpen support tickets: ").append(openTickets);
        if (avgFulfilmentMin != null) {
            body.append("\nAvg fulfilment: ").append(Math.round(avgFulfilmentMin)).append(" min");
        }
        staffNotifier.notifyStoreStaff(store.getId(), "OUTLET_DAILY_REPORT",
                "Daily report — " + store.getName() + " (" + day + ")",
                body.toString(),
                "{\"storeId\":" + store.getId() + ",\"date\":\"" + day + "\"}");
    }

    private Double averageFulfilment(Long storeId, Instant from, Instant to) {
        List<Order> delivered = orderRepository.deliveredInRange(List.of(storeId), from, to);
        double sum = 0;
        int n = 0;
        for (Order o : delivered) {
            if (o.getDeliveredAt() != null && o.getPlacedAt() != null) {
                sum += ChronoUnit.MINUTES.between(o.getPlacedAt(), o.getDeliveredAt());
                n++;
            }
        }
        return n == 0 ? null : sum / n;
    }
}
