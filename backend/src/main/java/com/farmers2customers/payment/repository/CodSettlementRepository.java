package com.farmers2customers.payment.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.payment.entity.CodSettlement;

public interface CodSettlementRepository extends JpaRepository<CodSettlement, Long> {
    Optional<CodSettlement> findByStoreIdAndPeriodDate(Long storeId, LocalDate periodDate);

    @Query("select s from CodSettlement s where (:storeId is null or s.storeId = :storeId) "
            + "and (:from is null or s.periodDate >= :from) "
            + "and (:to is null or s.periodDate <= :to) "
            + "order by s.periodDate desc, s.storeId")
    Page<CodSettlement> search(@Param("storeId") Long storeId,
                               @Param("from") LocalDate from,
                               @Param("to") LocalDate to,
                               Pageable pageable);

    @Query("select distinct o.storeId from Order o join Payment p on p.orderId = o.id "
            + "where p.method = 'COD' and p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') "
            + "and p.paidAt >= :from and p.paidAt < :to")
    List<Long> findCodStoresWithCaptures(@Param("from") java.time.Instant from,
                                         @Param("to") java.time.Instant to);
}
