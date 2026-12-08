package com.farmers2customers.support.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Immutable audit row recording one {@link SupportTicket} status transition. */
@Entity
@Table(name = "support_ticket_status_history")
public class SupportTicketStatusHistory {

    public static final String ACTOR_SYSTEM = "SYSTEM";
    public static final String ACTOR_CUSTOMER = "CUSTOMER";
    public static final String ACTOR_STAFF = "STAFF";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "from_status", length = 30)
    private String fromStatus;

    @Column(name = "to_status", nullable = false, length = 30)
    private String toStatus;

    @Column(name = "actor_id")
    private Long actorId;

    @Column(name = "actor_kind", nullable = false, length = 10)
    private String actorKind = ACTOR_SYSTEM;

    @Column(length = 300)
    private String note;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SupportTicketStatusHistory() {}

    public static SupportTicketStatusHistory of(Long ticketId, String from, String to, Long actorId, String actorKind, String note) {
        SupportTicketStatusHistory h = new SupportTicketStatusHistory();
        h.ticketId = ticketId;
        h.fromStatus = from;
        h.toStatus = to;
        h.actorId = actorId;
        h.actorKind = actorKind;
        h.note = note;
        return h;
    }

    public Long getId() { return id; }
    public Long getTicketId() { return ticketId; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public Long getActorId() { return actorId; }
    public String getActorKind() { return actorKind; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
}
