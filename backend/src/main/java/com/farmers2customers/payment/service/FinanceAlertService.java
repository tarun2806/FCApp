package com.farmers2customers.payment.service;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.payment.entity.FinanceAlert;
import com.farmers2customers.payment.repository.FinanceAlertRepository;

/**
 * Durable finance alert queue (PAY-35/PAY-38). Sweeps raise alerts via
 * {@link #raise} — the unique dedupe_key makes every alert exactly-once
 * across retries and scheduler runs. Finance staff work the queue through
 * acknowledge/resolve; automation never auto-resolves.
 */
@Service
@Transactional
public class FinanceAlertService {

    private static final Logger log = LoggerFactory.getLogger(FinanceAlertService.class);

    private final FinanceAlertRepository alertRepository;

    public FinanceAlertService(FinanceAlertRepository alertRepository) {
        this.alertRepository = alertRepository;
    }

    /**
     * Raises an alert unless one with the same dedupe_key already exists.
     * Returns true when a new row was created. Concurrent raisers race on the
     * unique constraint — the loser treats the duplicate as already-raised.
     */
    public boolean raise(String kind, String dedupeKey, String refType, String refId,
                         Long storeId, String detail) {
        if (alertRepository.findByDedupeKey(dedupeKey).isPresent()) {
            return false;
        }
        try {
            alertRepository.saveAndFlush(FinanceAlert.of(kind, dedupeKey, refType, refId,
                    storeId, detail == null ? null : detail.substring(0, Math.min(detail.length(), 1000))));
            return true;
        } catch (DataIntegrityViolationException e) {
            return false;
        }
    }

    @Transactional(readOnly = true)
    public Page<FinanceAlert> list(String status, Pageable pageable) {
        if (status == null || status.isBlank()) {
            return alertRepository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return alertRepository.findByStatusOrderByCreatedAtDesc(status.toUpperCase(), pageable);
    }

    public FinanceAlert acknowledge(Long id, Long userId) {
        FinanceAlert a = get(id);
        if (!"OPEN".equals(a.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Alert is " + a.getStatus() + ", only OPEN alerts can be acknowledged");
        }
        a.setStatus("ACKED");
        a.setAcknowledgedBy(userId);
        a.setAcknowledgedAt(Instant.now());
        return alertRepository.save(a);
    }

    public FinanceAlert resolve(Long id, Long userId) {
        FinanceAlert a = get(id);
        if ("RESOLVED".equals(a.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Alert already resolved");
        }
        a.setStatus("RESOLVED");
        a.setResolvedBy(userId);
        a.setResolvedAt(Instant.now());
        return alertRepository.save(a);
    }

    private FinanceAlert get(Long id) {
        return alertRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Finance alert not found"));
    }

    /** All currently-open alerts of a kind — used by sweeps that re-raise. */
    @Transactional(readOnly = true)
    public List<FinanceAlert> openByKind(String kind) {
        return alertRepository.findByStatus("OPEN").stream()
                .filter(a -> kind.equals(a.getKind())).toList();
    }
}
