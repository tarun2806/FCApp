package com.farmers2customers.notification.service;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.repository.OpsAlertRepository;

/**
 * Generic ops alert work queue (CRM-40/44, reused by later phases).
 * Same lifecycle as {@code FinanceAlertService}: sweeps raise deduped
 * alerts, operators acknowledge/resolve; automation never auto-resolves.
 */
@Service
public class OpsAlertService {

    private final OpsAlertRepository alertRepository;

    public OpsAlertService(OpsAlertRepository alertRepository) {
        this.alertRepository = alertRepository;
    }

    /**
     * Exactly-once raise: returns true when a new row was created. The
     * unique dedupe_key makes scheduler retries idempotent; a concurrent
     * loser treats the duplicate as already-raised.
     */
    @Transactional
    public boolean raise(String kind, String dedupeKey, String detail) {
        if (alertRepository.findByDedupeKey(dedupeKey).isPresent()) {
            return false;
        }
        try {
            alertRepository.saveAndFlush(OpsAlert.of(kind, dedupeKey, detail));
            return true;
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            return false;
        }
    }

    @Transactional(readOnly = true)
    public Page<OpsAlert> list(String status, Pageable pageable) {
        return status == null || status.isBlank()
                ? alertRepository.findAllByOrderByCreatedAtDesc(pageable)
                : alertRepository.findByStatusOrderByCreatedAtDesc(status, pageable);
    }

    @Transactional
    public OpsAlert acknowledge(Long id, Long userId) {
        OpsAlert a = alertRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Alert not found"));
        if (!"OPEN".equals(a.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Alert is " + a.getStatus() + ", only OPEN alerts can be acknowledged");
        }
        a.setStatus("ACKED");
        a.setAcknowledgedBy(userId);
        a.setAcknowledgedAt(Instant.now());
        return alertRepository.save(a);
    }

    @Transactional
    public OpsAlert resolve(Long id, Long userId) {
        OpsAlert a = alertRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Alert not found"));
        if ("RESOLVED".equals(a.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Alert already resolved");
        }
        a.setResolvedBy(userId);
        a.setResolvedAt(Instant.now());
        a.setStatus("RESOLVED");
        return alertRepository.save(a);
    }

    public Optional<OpsAlert> findByDedupeKey(String dedupeKey) {
        return alertRepository.findByDedupeKey(dedupeKey);
    }
}
