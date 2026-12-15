package com.farmers2customers.payment.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.payment.entity.SettlementBatch;

public interface SettlementBatchRepository extends JpaRepository<SettlementBatch, Long> {
    Optional<SettlementBatch> findByProviderAndProviderSettlementId(String provider, String providerSettlementId);
    Page<SettlementBatch> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /**
     * Local-side reconciliation view: ONLINE payments captured inside the
     * batch window whose provider_payment_id is absent from the batch lines —
     * i.e. money captured locally that the gateway has not settled/reported.
     */
    /** All locally-captured ONLINE payments inside the window (recon totals). */
    @Query("select p from Payment p where p.method = 'ONLINE' "
            + "and p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') "
            + "and p.paidAt >= :from and p.paidAt < :to")
    List<com.farmers2customers.order.entity.Payment> findCapturedOnlineInWindow(
            @Param("from") java.time.Instant from, @Param("to") java.time.Instant to);

    @Query("select p from Payment p join Order o on o.id = p.orderId "
            + "where p.method = 'ONLINE' and p.providerPaymentId is not null "
            + "and p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') "
            + "and p.paidAt >= :from and p.paidAt < :to "
            + "and p.providerPaymentId not in "
            + "(select l.providerPaymentId from SettlementLine l where l.batch.id = :batchId)")
    List<com.farmers2customers.order.entity.Payment> findUnsettledLocalPayments(
            @Param("batchId") Long batchId,
            @Param("from") java.time.Instant from,
            @Param("to") java.time.Instant to);
}
