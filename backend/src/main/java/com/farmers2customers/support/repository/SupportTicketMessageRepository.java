package com.farmers2customers.support.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.support.entity.SupportTicketMessage;

public interface SupportTicketMessageRepository extends JpaRepository<SupportTicketMessage, Long> {

    List<SupportTicketMessage> findByTicketIdOrderByCreatedAtAsc(Long ticketId);

    /** Customer-visible messages only (internal notes excluded). */
    @Query("select m from SupportTicketMessage m where m.ticketId = :ticketId "
            + "and m.kind <> 'INTERNAL_NOTE' order by m.createdAt asc, m.id asc")
    List<SupportTicketMessage> findVisibleByTicketId(@Param("ticketId") Long ticketId);

    /** Incremental poll: messages with id greater than the client's cursor. */
    @Query("select m from SupportTicketMessage m where m.ticketId = :ticketId "
            + "and m.id > :afterId order by m.id asc")
    List<SupportTicketMessage> findAfterId(@Param("ticketId") Long ticketId,
                                           @Param("afterId") long afterId);

    /** Latest customer-visible message on a ticket (for list previews). */
    Optional<SupportTicketMessage> findTopByTicketIdAndKindNotOrderByIdDesc(Long ticketId, String kind);

    /** Staff unread counts per ticket: customer messages newer than the staff
     *  read stamp. Returns [ticketId, count] rows. */
    @Query("select m.ticketId, count(m) from SupportTicketMessage m "
            + "where m.ticketId in :ticketIds and m.staff = false and m.kind = 'MESSAGE' "
            + "and (m.staffReadAt is null or m.createdAt > m.staffReadAt) group by m.ticketId")
    List<Object[]> unreadCountsForStaff(@Param("ticketIds") List<Long> ticketIds);

    /** Customer unread counts per ticket: staff messages newer than the
     *  customer read stamp. Returns [ticketId, count] rows. */
    @Query("select m.ticketId, count(m) from SupportTicketMessage m "
            + "where m.ticketId in :ticketIds and m.staff = true and m.kind = 'MESSAGE' "
            + "and (m.customerReadAt is null or m.createdAt > m.customerReadAt) group by m.ticketId")
    List<Object[]> unreadCountsForCustomer(@Param("ticketIds") List<Long> ticketIds);

    /** OPS-46: does any staff-visible reply exist on the ticket (legacy rows
     *  predate the first_staff_reply_at column). */
    boolean existsByTicketIdAndStaffTrueAndKind(Long ticketId, String kind);

    /** OPS-47: customer unread summary — [ticketsWithUnread, totalUnreadMessages]. */
    @Query("select count(distinct m.ticketId), count(m) from SupportTicketMessage m "
            + "join SupportTicket t on t.id = m.ticketId "
            + "where t.userId = :userId and m.staff = true and m.kind = 'MESSAGE' "
            + "and (m.customerReadAt is null or m.createdAt > m.customerReadAt)")
    List<Object[]> unreadSummaryForCustomer(@Param("userId") Long userId);

    /** OPS-47: staff unread summary over in-scope tickets —
     *  [ticketsWithUnread, totalUnreadMessages]. */
    @Query("select count(distinct t.id), count(m) from SupportTicket t "
            + "join SupportTicketMessage m on m.ticketId = t.id "
            + "where m.staff = false and m.kind = 'MESSAGE' "
            + "and (m.staffReadAt is null or m.createdAt > m.staffReadAt) "
            + "and t.status <> 'CLOSED' "
            + "and (:scopeAll = true or t.assignedTo = :selfId or t.storeId in :scopeStoreIds)")
    List<Object[]> unreadSummaryForStaff(@Param("scopeAll") boolean scopeAll,
                                         @Param("selfId") Long selfId,
                                         @Param("scopeStoreIds") List<Long> scopeStoreIds);

    /** Batch-stamp read cursors for one side of the conversation. */
    @Modifying
    @Query("update SupportTicketMessage m set m.staffReadAt = :at where m.ticketId = :ticketId "
            + "and m.staff = false and m.kind = 'MESSAGE' and (m.staffReadAt is null or m.staffReadAt < :at)")
    int markStaffRead(@Param("ticketId") Long ticketId, @Param("at") Instant at);

    @Modifying
    @Query("update SupportTicketMessage m set m.customerReadAt = :at where m.ticketId = :ticketId "
            + "and m.staff = true and m.kind = 'MESSAGE' and (m.customerReadAt is null or m.customerReadAt < :at)")
    int markCustomerRead(@Param("ticketId") Long ticketId, @Param("at") Instant at);
}
