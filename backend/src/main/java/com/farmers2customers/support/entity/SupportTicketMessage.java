package com.farmers2customers.support.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Single message inside a {@link SupportTicket} thread. {@code isStaff}
 *  distinguishes agent replies from customer messages; {@code senderId} is
 *  the user who wrote it (null only for system-generated rows). */
@Entity
@Table(name = "support_ticket_messages")
public class SupportTicketMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "sender_id")
    private Long senderId;

    @Column(name = "is_staff", nullable = false)
    private boolean staff;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SupportTicketMessage() {}

    private SupportTicketMessage(Long ticketId, Long senderId, boolean staff, String body) {
        this.ticketId = ticketId;
        this.senderId = senderId;
        this.staff = staff;
        this.body = body;
    }

    public static SupportTicketMessage of(Long ticketId, Long senderId, boolean staff, String body) {
        return new SupportTicketMessage(ticketId, senderId, staff, body);
    }

    public Long getId() { return id; }
    public Long getTicketId() { return ticketId; }
    public Long getSenderId() { return senderId; }
    public boolean isStaff() { return staff; }
    public String getBody() { return body; }
    public Instant getCreatedAt() { return createdAt; }
}
