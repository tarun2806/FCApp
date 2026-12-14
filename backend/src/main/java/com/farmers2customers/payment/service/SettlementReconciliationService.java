package com.farmers2customers.payment.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.order.entity.Payment;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.payment.entity.FinanceAlert;
import com.farmers2customers.payment.entity.SettlementBatch;
import com.farmers2customers.payment.entity.SettlementLine;
import com.farmers2customers.payment.repository.SettlementBatchRepository;
import com.farmers2customers.payment.repository.SettlementLineRepository;

/**
 * Gateway settlement reconciliation (PAY-37). Finance imports a provider
 * settlement report (JSON lines — n8n can transform CSV exports); each line
 * is matched to a local payment by (provider, provider_payment_id). The
 * reconciliation report compares gateway-reported totals against local
 * captured-minus-refunded amounts for the batch window and lists payments
 * captured locally but absent from the settlement.
 */
@Service
@Transactional
public class SettlementReconciliationService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final int MAX_UNSETTLED_LISTED = 100;

    public record LineInput(String providerPaymentId, BigDecimal grossAmount,
                            BigDecimal feeAmount, BigDecimal netAmount, Instant settledAt) {}

    public record ImportResult(Long batchId, int linesImported, boolean replayed) {}

    public record LineReport(Long id, String providerPaymentId, Long paymentId,
                             BigDecimal grossAmount, BigDecimal feeAmount, BigDecimal netAmount,
                             Instant settledAt, String matchStatus) {}

    public record Reconciliation(Long batchId, String provider, String providerSettlementId,
                                 String status, BigDecimal grossAmount, BigDecimal feeAmount,
                                 BigDecimal netAmount,
                                 long matched, long amountMismatch, long unmatched,
                                 BigDecimal localCaptured, int unsettledLocalCount,
                                 List<Payment> unsettledLocalPayments,
                                 List<LineReport> lines) {}

    private final SettlementBatchRepository batchRepository;
    private final SettlementLineRepository lineRepository;
    private final PaymentRepository paymentRepository;
    private final FinanceAlertService financeAlertService;

    public SettlementReconciliationService(SettlementBatchRepository batchRepository,
                                           SettlementLineRepository lineRepository,
                                           PaymentRepository paymentRepository,
                                           FinanceAlertService financeAlertService) {
        this.batchRepository = batchRepository;
        this.lineRepository = lineRepository;
        this.paymentRepository = paymentRepository;
        this.financeAlertService = financeAlertService;
    }

    /**
     * Imports a settlement batch. Idempotent on (provider,
     * providerSettlementId): a replay returns the existing batch untouched.
     */
    public ImportResult importBatch(String provider, String providerSettlementId,
                                    LocalDate periodStart, LocalDate periodEnd,
                                    String currency, String note,
                                    List<LineInput> lines, Long userId) {
        if (provider == null || provider.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "provider is required");
        }
        if (providerSettlementId == null || providerSettlementId.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "providerSettlementId is required");
        }
        if (lines == null || lines.isEmpty()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "at least one settlement line is required");
        }
        String prov = provider.toUpperCase();
        var existing = batchRepository.findByProviderAndProviderSettlementId(
                prov, providerSettlementId);
        if (existing.isPresent()) {
            return new ImportResult(existing.get().getId(),
                    existing.get().getLines().size(), true);
        }

        SettlementBatch batch = SettlementBatch.of(prov, providerSettlementId,
                periodStart, periodEnd, currency, userId);
        batch.setNote(note);
        BigDecimal gross = BigDecimal.ZERO, fee = BigDecimal.ZERO, net = BigDecimal.ZERO;
        for (LineInput in : lines) {
            if (in.providerPaymentId() == null || in.providerPaymentId().isBlank()
                    || in.grossAmount() == null || in.netAmount() == null) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "each line requires providerPaymentId, grossAmount and netAmount");
            }
            SettlementLine line = SettlementLine.of(in.providerPaymentId(), in.grossAmount(),
                    in.feeAmount(), in.netAmount(), in.settledAt());
            batch.addLine(line);
            match(line);
            gross = gross.add(in.grossAmount());
            fee = fee.add(in.feeAmount() == null ? BigDecimal.ZERO : in.feeAmount());
            net = net.add(in.netAmount());
        }
        batch.setGrossAmount(gross);
        batch.setFeeAmount(fee);
        batch.setNetAmount(net);
        SettlementBatch saved = batchRepository.save(batch);
        return new ImportResult(saved.getId(), lines.size(), false);
    }

    /** Matches a line to the local payment and flags gross-amount mismatches. */
    private void match(SettlementLine line) {
        paymentRepository
                .findByProviderAndProviderPaymentId(
                        line.getBatch().getProvider(), line.getProviderPaymentId())
                .ifPresentOrElse(p -> {
                    line.setPaymentId(p.getId());
                    line.setMatchStatus(
                            line.getGrossAmount().compareTo(p.getAmount()) == 0
                                    ? "MATCHED" : "AMOUNT_MISMATCH");
                }, () -> line.setMatchStatus("UNMATCHED"));
    }

    /**
     * Reconciliation report for an imported batch: per-line match status,
     * gateway totals vs local captured-minus-refunded in the window, and the
     * list of local payments missing from the settlement. Marks the batch
     * RECONCILED and raises SETTLEMENT_DISCREPANCY when unmatched lines or
     * unsettled local payments exist.
     */
    public Reconciliation reconcile(Long batchId) {
        SettlementBatch b = getBatch(batchId);
        List<SettlementLine> lines = lineRepository.findByBatchIdOrderById(batchId);
        long matched = lines.stream().filter(l -> "MATCHED".equals(l.getMatchStatus())).count();
        long mismatch = lines.stream().filter(l -> "AMOUNT_MISMATCH".equals(l.getMatchStatus())).count();
        long unmatched = lines.stream().filter(l -> "UNMATCHED".equals(l.getMatchStatus())).count();

        Instant from = b.getPeriodStart() == null ? Instant.EPOCH
                : b.getPeriodStart().atStartOfDay(IST).toInstant();
        Instant to = b.getPeriodEnd() == null ? Instant.now().plusSeconds(86400)
                : b.getPeriodEnd().plusDays(1).atStartOfDay(IST).toInstant();
        List<Payment> unsettled = batchRepository
                .findUnsettledLocalPayments(batchId, from, to);
        BigDecimal localCaptured = batchRepository.findCapturedOnlineInWindow(from, to).stream()
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<LineReport> reports = lines.stream().map(l -> new LineReport(
                l.getId(), l.getProviderPaymentId(), l.getPaymentId(), l.getGrossAmount(),
                l.getFeeAmount(), l.getNetAmount(), l.getSettledAt(), l.getMatchStatus()))
                .toList();

        if (!"RECONCILED".equals(b.getStatus())) {
            b.setStatus("RECONCILED");
            batchRepository.save(b);
        }
        if (unmatched > 0 || mismatch > 0 || !unsettled.isEmpty()) {
            financeAlertService.raise(FinanceAlert.KIND_SETTLEMENT_DISCREPANCY,
                    "SETTLEMENT_DISCREPANCY:" + b.getId(), "SETTLEMENT_BATCH",
                    String.valueOf(b.getId()), null,
                    "Settlement " + b.getProviderSettlementId() + " (" + b.getProvider()
                            + "): " + matched + " matched, " + mismatch + " amount-mismatch, "
                            + unmatched + " unmatched lines, " + unsettled.size()
                            + " local payment(s) not in settlement");
        }
        return new Reconciliation(b.getId(), b.getProvider(), b.getProviderSettlementId(),
                b.getStatus(), b.getGrossAmount(), b.getFeeAmount(), b.getNetAmount(),
                matched, mismatch, unmatched, localCaptured,
                unsettled.size(),
                unsettled.stream().limit(MAX_UNSETTLED_LISTED).toList(), reports);
    }

    @Transactional(readOnly = true)
    public Page<SettlementBatch> list(Pageable pageable) {
        return batchRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Transactional(readOnly = true)
    public SettlementBatch getBatch(Long id) {
        return batchRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND,
                        "Settlement batch not found"));
    }
}
