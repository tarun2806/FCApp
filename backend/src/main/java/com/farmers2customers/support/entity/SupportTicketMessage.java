package com.farmers2customers.support.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Single entry inside a {@link SupportTicket} thread. {@code isStaff}
 *  distinguishes agent replies from customer messages; {@code senderId} is
 *  the user who wrote it (null only for system-generated rows). {@code kind}
 *  separates customer-visible messages ({@code MESSAGE}) from staff-only
 *  internal notes ({@code INTERNAL_NOTE}). */
@Entity
@Table(name = "support_ticket_messages")
public class SupportTicketMessage {

    public static final String KIND_MESSAGE = "MESSAGE";
    public static final String KIND_INTERNAL_NOTE = "INTERNAL_NOTE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "sender_id")
    private Long senderId;

    @Column(name = "is_staff", nullable = false)
    private boolean staff;

    @Column(name = "kind", nullable = false, length = 20)
    private String kind = KIND_MESSAGE;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(name = "attachment_url", length = 500)
    private String attachmentUrl;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "customer_read_at")
    private Instant customerReadAt;

    @Column(name = "staff_read_at")
    private Instant staffReadAt;

    protected SupportTicketMessage() {}

    private SupportTicketMessage(Long ticketId, Long senderId, boolean staff, String kind, String body) {
        this.ticketId = ticketId;
        this.senderId = senderId;
        this.staff = staff;
        this.kind = kind;
        this.body = body;
    }

    public static SupportTicketMessage of(Long ticketId, Long senderId, boolean staff, String body) {
        return new SupportTicketMessage(ticketId, senderId, staff, KIND_MESSAGE, body);
    }

    public static SupportTicketMessage internalNote(Long ticketId, Long senderId, String body) {
        SupportTicketMessage m = new SupportTicketMessage(ticketId, senderId, true, KIND_INTERNAL_NOTE, body);
        m.customerReadAt = Instant.now(); // notes are never "unread" for the customer
        return m;
    }

    public Long getId() { return id; }
    public Long getTicketId() { return ticketId; }
    public Long getSenderId() { return senderId; }
    public boolean isStaff() { return staff; }
    public String getKind() { return kind; }
    public boolean isInternalNote() { return KIND_INTERNAL_NOTE.equals(kind); }
    public String getBody() { return body; }
    public String getAttachmentUrl() { return attachmentUrl; }
    public void setAttachmentUrl(String v) { attachmentUrl = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCustomerReadAt() { return customerReadAt; }
    public Instant getStaffReadAt() { return staffReadAt; }

    /** Stamp the customer's read cursor when the customer views the thread. */
    public void markCustomerRead(Instant at) { if (customerReadAt == null || at.isAfter(customerReadAt)) customerReadAt = at; }
    /** Stamp the staff read cursor when staff views the thread. */
    public void markStaffRead(Instant at) { if (staffReadAt == null || at.isAfter(staffReadAt)) staffReadAt = at; }
}
