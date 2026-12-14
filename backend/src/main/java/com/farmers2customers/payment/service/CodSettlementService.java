package com.farmers2customers.payment.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.order.entity.Payment;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.payment.entity.CodSettlement;
import com.farmers2customers.payment.entity.FinanceAlert;
import com.farmers2customers.payment.entity.Refund;
import com.farmers2customers.payment.repository.CodSettlementRepository;
import com.farmers2customers.payment.repository.RefundRepository;

/**
 * COD collection + settlement (PAY-36). The sweep opens one OPEN settlement
 * per (store, IST day) that had COD captures; finance records the amount
 * actually remitted by the rider/partner via {@link #settle}. A negative
 * variance (shortage) raises a deduped COD_SHORTAGE finance alert.
 */
@Service
@Transactional
public class CodSettlementService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final CodSettlementRepository settlementRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final FinanceAlertService financeAlertService;

    public CodSettlementService(CodSettlementRepository settlementRepository,
                                PaymentRepository paymentRepository,
                                RefundRepository refundRepository,
                                FinanceAlertService financeAlertService) {
        this.settlementRepository = settlementRepository;
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.financeAlertService = financeAlertService;
    }

    /**
     * Opens OPEN settlement drafts for yesterday (IST) for every store that
     * had COD captures and lacks a row. Idempotent via the
     * (store_id, period_date) unique key — safe to run every sweep.
     */
    public int openDailyDrafts() {
        LocalDate yesterday = LocalDate.now(IST).minusDays(1);
        Instant from = yesterday.atStartOfDay(IST).toInstant();
        Instant to = yesterday.plusDays(1).atStartOfDay(IST).toInstant();
        int opened = 0;
        for (Long storeId : settlementRepository.findCodStoresWithCaptures(from, to)) {
            if (settlementRepository.findByStoreIdAndPeriodDate(storeId, yesterday).isEmpty()) {
                settlementRepository.save(compute(storeId, yesterday));
                opened++;
            }
        }
        return opened;
    }

    /** Manual (re)generate for an arbitrary store/day — upserts the draft. */
    public CodSettlement generate(Long storeId, LocalDate periodDate) {
        return settlementRepository.findByStoreIdAndPeriodDate(storeId, periodDate)
                .map(existing -> {
                    if ("OPEN".equals(existing.getStatus())) {
                        applyAmounts(existing);
                        return settlementRepository.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> settlementRepository.save(compute(storeId, periodDate)));
    }

    /**
     * Records the remitted amount and closes the settlement. variance =
     * collected - expected; a negative variance raises COD_SHORTAGE.
     */
    public CodSettlement settle(Long id, BigDecimal collectedAmount, String note, Long userId) {
        CodSettlement s = get(id);
        if (!"OPEN".equals(s.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Settlement already " + s.getStatus());
        }
        if (collectedAmount == null || collectedAmount.signum() < 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "collectedAmount must be >= 0");
        }
        s.setCollectedAmount(collectedAmount);
        s.setVarianceAmount(collectedAmount.subtract(s.getExpectedAmount()));
        s.setNote(note);
        s.setStatus("SETTLED");
        s.setSettledBy(userId);
        s.setSettledAt(Instant.now());
        CodSettlement saved = settlementRepository.save(s);
        if (saved.getVarianceAmount() != null && saved.getVarianceAmount().signum() < 0) {
            financeAlertService.raise(FinanceAlert.KIND_COD_SHORTAGE,
                    "COD_SHORTAGE:" + saved.getId(), "COD_SETTLEMENT",
                    String.valueOf(saved.getId()), saved.getStoreId(),
                    "COD settlement " + saved.getId() + " store " + saved.getStoreId()
                            + " day " + saved.getPeriodDate() + ": expected "
                            + saved.getExpectedAmount() + " collected " + collectedAmount
                            + " variance " + saved.getVarianceAmount());
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<CodSettlement> list(Long storeId, LocalDate from, LocalDate to, Pageable pageable) {
        return settlementRepository.search(storeId, from, to, pageable);
    }

    @Transactional(readOnly = true)
    public CodSettlement get(Long id) {
        return settlementRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND,
                        "COD settlement not found"));
    }

    private CodSettlement compute(Long storeId, LocalDate periodDate) {
        CodSettlement s = CodSettlement.of(storeId, periodDate);
        applyAmounts(s);
        return s;
    }

    /** Recomputes expected (gross COD captured) + refunded for the day. */
    private void applyAmounts(CodSettlement s) {
        Instant from = s.getPeriodDate().atStartOfDay(IST).toInstant();
        Instant to = s.getPeriodDate().plusDays(1).atStartOfDay(IST).toInstant();
        List<Payment> payments = paymentRepository.findCodCapturedForStore(s.getStoreId(), from, to);
        Map<Long, Payment> byId = new HashMap<>();
        BigDecimal expected = BigDecimal.ZERO;
        for (Payment p : payments) {
            byId.put(p.getId(), p);
            expected = expected.add(p.getAmount() == null ? BigDecimal.ZERO : p.getAmount());
        }
        BigDecimal refunded = BigDecimal.ZERO;
        if (!byId.isEmpty()) {
            for (Refund r : refundRepository.findByPaymentIdIn(byId.keySet())) {
                if ("PROCESSED".equals(r.getStatus())) {
                    refunded = refunded.add(r.getAmount() == null ? BigDecimal.ZERO : r.getAmount());
                }
            }
        }
        s.setExpectedAmount(expected);
        s.setRefundedAmount(refunded);
    }
}
