package com.farmers2customers.support.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.support.entity.SupportTicket;

public interface SupportTicketRepository extends JpaRepository<SupportTicket, Long> {

    Page<SupportTicket> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<SupportTicket> findByIdAndUserId(Long id, Long userId);

    @Query("select count(t) from SupportTicket t where t.status in ('OPEN','IN_PROGRESS','WAITING_FOR_CUSTOMER') "
            + "and (:storeIds is null or t.storeId in :storeIds)")
    long countOpenByScope(@Param("storeIds") java.util.Collection<Long> storeIds);

    /** OPS-46: non-terminal tickets with no staff reply yet, created before cutoff. */
    List<SupportTicket> findTop200ByStatusInAndFirstStaffReplyAtIsNullAndCreatedAtBeforeOrderByCreatedAtAsc(
            java.util.Collection<String> statuses, java.time.Instant cutoff);

    /** OPS-46: non-terminal tickets created before cutoff (resolution SLA). */
    List<SupportTicket> findTop200ByStatusInAndCreatedAtBeforeOrderByCreatedAtAsc(
            java.util.Collection<String> statuses, java.time.Instant cutoff);

    /** OPS-45: open-ticket load per assignee for least-loaded routing. */
    long countByAssignedToAndStatusIn(Long assignedTo, java.util.Collection<String> statuses);

    /** Staff inbox: status/category/priority/store/assignee filters plus a
     *  free-text search across ticket number, subject and order id. Ordered by
     *  latest activity. {@code scopeAll} bypasses outlet scoping (SUPER_ADMIN,
     *  BUSINESS_OWNER, SUPPORT_STAFF); otherwise a staff member sees only
     *  tickets assigned to them or linked to their assigned stores. */
    @Query("select t from SupportTicket t where "
            + "(:status is null or t.status = :status) "
            + "and (:category is null or t.category = :category) "
            + "and (:priority is null or t.priority = :priority) "
            + "and (:storeId is null or t.storeId = :storeId) "
            + "and (:assignedTo is null or t.assignedTo = :assignedTo) "
            + "and (:unassignedOnly = false or t.assignedTo is null) "
            + "and (:scopeAll = true or t.assignedTo = :selfId or t.storeId in :scopeStoreIds) "
            + "and (:search is null or lower(t.ticketNumber) like lower(concat('%', :search, '%')) "
            + "     or lower(t.subject) like lower(concat('%', :search, '%')) "
            + "     or cast(t.orderId as string) like concat('%', :search, '%')) "
            + "order by coalesce(t.lastMessageAt, t.updatedAt) desc, t.id desc")
    Page<SupportTicket> staffQueue(@Param("status") String status,
                                   @Param("category") String category,
                                   @Param("priority") String priority,
                                   @Param("storeId") Long storeId,
                                   @Param("assignedTo") Long assignedTo,
                                   @Param("unassignedOnly") boolean unassignedOnly,
                                   @Param("scopeAll") boolean scopeAll,
                                   @Param("selfId") Long selfId,
                                   @Param("scopeStoreIds") List<Long> scopeStoreIds,
                                   @Param("search") String search,
                                   Pageable pageable);
}
