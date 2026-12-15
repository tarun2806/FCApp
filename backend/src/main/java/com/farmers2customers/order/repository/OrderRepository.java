package com.farmers2customers.order.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.order.entity.Order;

public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByOrderNumber(String orderNumber);
    Optional<Order> findByIdAndUserId(Long id, Long userId);
    Optional<Order> findByIdempotencyKey(String idempotencyKey);
    Page<Order> findByUserIdOrderByPlacedAtDesc(Long userId, Pageable pageable);
    Page<Order> findByUserIdAndStatusOrderByPlacedAtDesc(Long userId, String status, Pageable pageable);

    @Query("select o from Order o where o.storeId = :storeId "
            + "and (:status is null or o.status = :status) "
            + "and (:from is null or o.placedAt >= :from) "
            + "and (:to is null or o.placedAt <= :to) "
            + "and (:q is null or lower(o.orderNumber) like lower(concat('%', :q, '%')) "
            + "or lower(o.contactName) like lower(concat('%', :q, '%')) "
            + "or o.contactPhone like concat('%', :q, '%')) "
            + "and (:paymentStatus is null or exists (select p.id from Payment p "
            + "where p.orderId = o.id and p.status = :paymentStatus)) "
            + "order by o.placedAt desc")
    Page<Order> queue(@Param("storeId") Long storeId, @Param("status") String status,
                      @Param("from") java.time.Instant from, @Param("to") java.time.Instant to,
                      @Param("q") String query, @Param("paymentStatus") String paymentStatus,
                      Pageable pageable);

    @Query("select o from Order o where (:storeIds is null or o.storeId in :storeIds) "
            + "and (:status is null or o.status = :status) "
            + "and (:from is null or o.placedAt >= :from) "
            + "and (:to is null or o.placedAt <= :to) "
            + "and (:q is null or lower(o.orderNumber) like lower(concat('%', :q, '%')) "
            + "or lower(o.contactName) like lower(concat('%', :q, '%')) "
            + "or o.contactPhone like concat('%', :q, '%')) "
            + "and (:paymentStatus is null or exists (select p.id from Payment p "
            + "where p.orderId = o.id and p.status = :paymentStatus)) "
            + "order by o.placedAt desc")
    Page<Order> queueAll(@Param("storeIds") java.util.Collection<Long> storeIds,
                         @Param("status") String status,
                         @Param("from") java.time.Instant from, @Param("to") java.time.Instant to,
                         @Param("q") String query, @Param("paymentStatus") String paymentStatus,
                         Pageable pageable);

    @Query("select o.userId, count(o), coalesce(sum(case when o.status not in ('CANCELLED','FAILED') then o.totalAmount else 0 end), 0), max(o.placedAt) "
            + "from Order o where o.userId in :userIds group by o.userId")
    List<Object[]> customerOrderStats(@Param("userIds") java.util.Collection<Long> userIds);

    @Query("select count(o) from Order o where (:storeIds is null or o.storeId in :storeIds) and o.status in :statuses")
    long countByStoreIdsAndStatusIn(@Param("storeIds") java.util.Collection<Long> storeIds,
                                    @Param("statuses") java.util.Collection<String> statuses);

    @Query("select o from Order o where o.status in :statuses order by o.placedAt asc")
    List<Order> findByStatusIn(java.util.Collection<String> statuses);

    /** ORD-09 duplicate-anomaly sweep: orders placed since {@code since}, excluding dead statuses. */
    @Query("select o from Order o where o.placedAt >= :since and o.status not in :excluded "
            + "order by o.userId, o.placedAt")
    List<Order> findPlacedSinceExcluding(@Param("since") java.time.Instant since,
                                         @Param("excluded") java.util.Collection<String> excluded);

    @Query("select o from Order o where (:storeId is null or o.storeId = :storeId) "
            + "and (:from is null or o.placedAt >= :from) "
            + "and (:to is null or o.placedAt <= :to) order by o.placedAt desc")
    Page<Order> reconOrders(@Param("storeId") Long storeId,
                            @Param("from") java.time.Instant from,
                            @Param("to") java.time.Instant to, Pageable pageable);

    /** Sales aggregates per outlet over [from,to); excludes cancelled/failed orders. */
    @Query("select o.storeId, count(o), coalesce(sum(o.subtotal),0), "
            + "coalesce(sum(o.discountAmount),0), coalesce(sum(o.deliveryFee),0), "
            + "coalesce(sum(o.taxAmount),0), coalesce(sum(o.totalAmount),0) "
            + "from Order o where (:storeIds is null or o.storeId in :storeIds) "
            + "and o.placedAt >= :from and o.placedAt < :to "
            + "and o.status not in ('CANCELLED','FAILED') group by o.storeId")
    List<Object[]> salesAggregate(@Param("storeIds") java.util.Collection<Long> storeIds,
                                  @Param("from") java.time.Instant from,
                                  @Param("to") java.time.Instant to);

    /** Order counts grouped by status over [from,to). */
    @Query("select o.status, count(o) from Order o where (:storeIds is null or o.storeId in :storeIds) "
            + "and o.placedAt >= :from and o.placedAt < :to group by o.status")
    List<Object[]> statusCounts(@Param("storeIds") java.util.Collection<Long> storeIds,
                                @Param("from") java.time.Instant from,
                                @Param("to") java.time.Instant to);

    /** Placed timestamp and totalAmount for daily revenue aggregation over [from,to). */
    @Query("select o.placedAt, o.totalAmount from Order o where (:storeIds is null or o.storeId in :storeIds) "
            + "and o.placedAt >= :from and o.placedAt < :to "
            + "and o.status not in ('CANCELLED','FAILED')")
    List<Object[]> placedAmounts(@Param("storeIds") java.util.Collection<Long> storeIds,
                                 @Param("from") java.time.Instant from,
                                 @Param("to") java.time.Instant to);

    /** Orders awaiting dispatch whose status last changed before {@code before}. */
    List<Order> findTop50ByStatusInAndUpdatedAtBeforeOrderByUpdatedAtAsc(
            java.util.Collection<String> statuses, java.time.Instant before);

    /** Oldest PLACED orders for the acknowledgement-SLA sweep. */
    List<Order> findTop200ByStatusAndPlacedAtBeforeOrderByPlacedAtAsc(
            String status, java.time.Instant before);

    /** In-flight fulfilment orders for the preparation-SLA sweep. */
    List<Order> findTop200ByStatusInOrderByUpdatedAtAsc(java.util.Collection<String> statuses);

    /** Non-terminal orders already booked into a delivery slot — DEL-30 capacity count. */
    long countByStoreIdAndDeliverySlotIdAndStatusNotIn(Long storeId, Long deliverySlotId,
                                                     java.util.Collection<String> statuses);

    /** OPS-48: non-cancelled/non-failed GMV for one store in [from,to). */
    @Query("select coalesce(sum(o.totalAmount), 0) from Order o where o.storeId = :storeId "
            + "and o.placedAt >= :from and o.placedAt < :to "
            + "and o.status not in ('CANCELLED','FAILED')")
    java.math.BigDecimal gmvBetween(@Param("storeId") Long storeId,
                                    @Param("from") java.time.Instant from,
                                    @Param("to") java.time.Instant to);

    /** Delivered orders in range for fulfilment-time computation. */
    @Query("select o from Order o where (:storeIds is null or o.storeId in :storeIds) "
            + "and o.status = 'DELIVERED' and o.deliveredAt is not null "
            + "and o.placedAt >= :from and o.placedAt < :to")
    List<Order> deliveredInRange(@Param("storeIds") java.util.Collection<Long> storeIds,
                                 @Param("from") java.time.Instant from,
                                 @Param("to") java.time.Instant to);
}
