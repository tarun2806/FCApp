package com.farmers2customers.support.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "support_tickets")
public class SupportTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_number", nullable = false, unique = true, length = 30)
    private String ticketNumber;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "order_id")
    private Long orderId;

    @Column(name = "store_id")
    private Long storeId;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(nullable = false, length = 20)
    private String category = "OTHER";

    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    @Column(nullable = false, length = 10)
    private String priority = "NORMAL";

    @Column(name = "assigned_to")
    private Long assignedTo;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "last_message_at")
    private Instant lastMessageAt;

    /** OPS-46: first staff reply — NULL until support responds. Drives the
     *  first-response SLA sweep. */
    @Column(name = "first_staff_reply_at")
    private Instant firstStaffReplyAt;

    protected SupportTicket() {}

    public static SupportTicket of(Long userId, Long orderId, Long storeId, String subject, String category, String priority) {
        SupportTicket t = new SupportTicket();
        t.userId = userId;
        t.orderId = orderId;
        t.storeId = storeId;
        t.subject = subject;
        t.category = category == null ? "OTHER" : category.toUpperCase();
        t.priority = priority == null ? "NORMAL" : priority.toUpperCase();
        return t;
    }

    public Long getId() { return id; }
    public String getTicketNumber() { return ticketNumber; }
    public void setTicketNumber(String v) { ticketNumber = v; }
    public Long getUserId() { return userId; }
    public Long getOrderId() { return orderId; }
    public Long getStoreId() { return storeId; }
    public void setStoreId(Long v) { storeId = v; }
    public String getSubject() { return subject; }
    public String getCategory() { return category; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public String getPriority() { return priority; }
    public void setPriority(String v) { priority = v; }
    public Long getAssignedTo() { return assignedTo; }
    public void setAssignedTo(Long v) { assignedTo = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant v) { resolvedAt = v; }
    public Instant getLastMessageAt() { return lastMessageAt; }
    public void setLastMessageAt(Instant v) { lastMessageAt = v; }
    public Instant getFirstStaffReplyAt() { return firstStaffReplyAt; }
    public void setFirstStaffReplyAt(Instant v) { firstStaffReplyAt = v; }
}
