package com.farmers2customers.payment.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.payment.entity.FinanceAlert;
import com.farmers2customers.payment.entity.Refund;
import com.farmers2customers.payment.repository.RefundRepository;

/**
 * Payment/fraud anomaly detection (PAY-38). Rules-based sweep raising
 * deduped finance_alerts — review-only, never mutates payments. All
 * thresholds are configurable; every alert carries a time-bucketed dedupe
 * key so a recurring condition re-alerts on the next bucket but never
 * double-fires within one.
 */
@Service
@Transactional
public class PaymentAnomalyService {

    private static final Logger log = LoggerFactory.getLogger(PaymentAnomalyService.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH");

    private final RefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final FinanceAlertService financeAlertService;

    private final BigDecimal largeRefundThreshold;
    private final long refundVelocityThreshold;
    private final long failureBurstThreshold;
    private final long volumeSpikeMinCount;
    private final double volumeSpikeFactor;

    public PaymentAnomalyService(
            RefundRepository refundRepository,
            PaymentRepository paymentRepository,
            FinanceAlertService financeAlertService,
            @Value("${f2c.payments.anomaly.large-refund-amount:50000}") BigDecimal largeRefundThreshold,
            @Value("${f2c.payments.anomaly.refund-velocity-count:5}") long refundVelocityThreshold,
            @Value("${f2c.payments.anomaly.failure-burst-count:10}") long failureBurstThreshold,
            @Value("${f2c.payments.anomaly.volume-spike-min-count:10}") long volumeSpikeMinCount,
            @Value("${f2c.payments.anomaly.volume-spike-factor:3.0}") double volumeSpikeFactor) {
        this.refundRepository = refundRepository;
        this.paymentRepository = paymentRepository;
        this.financeAlertService = financeAlertService;
        this.largeRefundThreshold = largeRefundThreshold;
        this.refundVelocityThreshold = refundVelocityThreshold;
        this.failureBurstThreshold = failureBurstThreshold;
        this.volumeSpikeMinCount = volumeSpikeMinCount;
        this.volumeSpikeFactor = volumeSpikeFactor;
    }

    /** Runs all anomaly rules; returns the number of newly-raised alerts. */
    public int sweepPaymentAnomalies() {
        int raised = 0;
        raised += sweepLargeRefunds();
        raised += sweepRefundVelocity();
        raised += sweepFailureBursts();
        raised += sweepVolumeSpikes();
        raised += sweepDuplicateCaptures();
        return raised;
    }

    /** Single refund above the configured amount threshold (last 24h). */
    private int sweepLargeRefunds() {
        Instant since = Instant.now().minus(24, ChronoUnit.HOURS);
        int raised = 0;
        for (Refund r : refundRepository.findByStatusAndProcessedAtAfter("PROCESSED", since)) {
            if (r.getAmount() != null && r.getAmount().compareTo(largeRefundThreshold) > 0
                    && financeAlertService.raise(FinanceAlert.KIND_LARGE_REFUND,
                            "LARGE_REFUND:" + r.getId(), "REFUND", String.valueOf(r.getId()),
                            null, "Refund " + r.getId() + " amount " + r.getAmount()
                                    + " exceeds threshold " + largeRefundThreshold)) {
                raised++;
            }
        }
        return raised;
    }

    /** Too many processed refunds for one store in 24h — possible refund abuse. */
    private int sweepRefundVelocity() {
        Instant to = Instant.now();
        Instant from = to.minus(24, ChronoUnit.HOURS);
        String dayKey = LocalDate.now(IST).format(DAY);
        int raised = 0;
        for (Object[] row : refundRepository.processedRefundsByStore(from, to)) {
            long storeId = ((Number) row[0]).longValue();
            long count = ((Number) row[1]).longValue();
            if (count >= refundVelocityThreshold
                    && financeAlertService.raise(FinanceAlert.KIND_REFUND_VELOCITY,
                            "REFUND_VELOCITY:" + storeId + ":" + dayKey, "STORE",
                            String.valueOf(storeId), storeId,
                            "Store " + storeId + " processed " + count
                                    + " refunds in 24h (threshold " + refundVelocityThreshold + ")")) {
                raised++;
            }
        }
        return raised;
    }

    /** Burst of FAILED payments for one store in the last hour. */
    private int sweepFailureBursts() {
        Instant to = Instant.now();
        Instant from = to.minus(1, ChronoUnit.HOURS);
        String hourKey = Instant.now().atZone(IST).format(HOUR);
        int raised = 0;
        for (Object[] row : paymentRepository.failedPaymentsByStore(from, to)) {
            long storeId = ((Number) row[0]).longValue();
            long count = ((Number) row[1]).longValue();
            if (count >= failureBurstThreshold
                    && financeAlertService.raise(FinanceAlert.KIND_PAYMENT_FAILURE_BURST,
                            "PAYMENT_FAILURE_BURST:" + storeId + ":" + hourKey, "STORE",
                            String.valueOf(storeId), storeId,
                            "Store " + storeId + " had " + count
                                    + " failed payments in the last hour (threshold "
                                    + failureBurstThreshold + ")")) {
                raised++;
            }
        }
        return raised;
    }

    /**
     * Today's captured ONLINE volume per store vs the trailing 7-day daily
     * average — spikes may indicate fraud or a broken integration.
     */
    private int sweepVolumeSpikes() {
        Instant now = Instant.now();
        Instant dayStart = LocalDate.now(IST).atStartOfDay(IST).toInstant();
        Instant weekStart = dayStart.minus(7, ChronoUnit.DAYS);
        Map<Long, long[]> today = new HashMap<>();
        for (Object[] row : paymentRepository.capturedOnlineByStore(dayStart, now)) {
            today.put(((Number) row[0]).longValue(),
                    new long[]{((Number) row[1]).longValue()});
        }
        Map<Long, Long> weekCounts = new HashMap<>();
        for (Object[] row : paymentRepository.capturedOnlineByStore(weekStart, dayStart)) {
            weekCounts.merge(((Number) row[0]).longValue(), ((Number) row[1]).longValue(), Long::sum);
        }
        String dayKey = LocalDate.now(IST).format(DAY);
        int raised = 0;
        for (Map.Entry<Long, long[]> e : today.entrySet()) {
            long storeId = e.getKey();
            long todayCount = e.getValue()[0];
            double avg = weekCounts.getOrDefault(storeId, 0L) / 7.0;
            if (todayCount >= volumeSpikeMinCount && todayCount > avg * volumeSpikeFactor
                    && financeAlertService.raise(FinanceAlert.KIND_VOLUME_SPIKE,
                            "VOLUME_SPIKE:" + storeId + ":" + dayKey, "STORE",
                            String.valueOf(storeId), storeId,
                            "Store " + storeId + " captured " + todayCount
                                    + " online payments today vs 7-day daily avg "
                                    + String.format("%.1f", avg))) {
                raised++;
            }
        }
        return raised;
    }

    /** Same provider_payment_id captured by more than one local payment. */
    private int sweepDuplicateCaptures() {
        int raised = 0;
        for (Object[] row : paymentRepository.duplicateCaptures()) {
            String provider = (String) row[0];
            String ppid = (String) row[1];
            long count = ((Number) row[2]).longValue();
            if (financeAlertService.raise(FinanceAlert.KIND_DUPLICATE_CAPTURE,
                    "DUPLICATE_CAPTURE:" + provider + ":" + ppid, "PAYMENT", ppid, null,
                    "Provider payment " + ppid + " (" + provider + ") captured by "
                            + count + " local payments")) {
                raised++;
            }
        }
        return raised;
    }
}
