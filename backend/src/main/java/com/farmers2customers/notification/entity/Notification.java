package com.farmers2customers.notification.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "notifications")
public class Notification {

    public enum Channel { PUSH, SMS, EMAIL, IN_APP }
    public enum Status { PENDING, SENT, FAILED, READ }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = 50)
    private String type;

    @Column(nullable = false, length = 20)
    private String channel;

    @Column(length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String body;

    @Column(name = "data_json", columnDefinition = "JSON")
    private String dataJson;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "read_at")
    private Instant readAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {}

    public static Notification of(Long userId, String type, String channel,
                                   String title, String body, String dataJson) {
        Notification n = new Notification();
        n.userId = userId;
        n.type = type;
        n.channel = channel;
        n.title = title;
        n.body = body;
        n.dataJson = dataJson;
        return n;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getType() { return type; }
    public String getChannel() { return channel; }
    public String getTitle() { return title; }
    public String getBody() { return body; }
    public String getDataJson() { return dataJson; }
    public String getStatus() { return status; }
    public Instant getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(Instant v) { scheduledAt = v; }
    public Instant getSentAt() { return sentAt; }
    public Instant getReadAt() { return readAt; }
    public Instant getCreatedAt() { return createdAt; }

    public void markSent() {
        status = "SENT";
        sentAt = Instant.now();
    }

    public void markFailed() {
        status = "FAILED";
    }

    public void markRead() {
        status = "READ";
        readAt = Instant.now();
    }
}
