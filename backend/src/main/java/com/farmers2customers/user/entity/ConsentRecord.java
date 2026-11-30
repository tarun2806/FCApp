package com.farmers2customers.user.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "consent_records")
public class ConsentRecord {

    public static final String MARKETING = "MARKETING";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "consent_type", nullable = false, length = 50)
    private String consentType;

    @Column(nullable = false)
    private boolean granted;

    @Column(length = 50)
    private String source;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ConsentRecord() {}

    public ConsentRecord(Long userId, String consentType, boolean granted, String source, String ipAddress) {
        this.userId = userId;
        this.consentType = consentType;
        this.granted = granted;
        this.source = source;
        this.ipAddress = ipAddress;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getConsentType() { return consentType; }
    public boolean isGranted() { return granted; }
    public String getSource() { return source; }
    public String getIpAddress() { return ipAddress; }
    public Instant getCreatedAt() { return createdAt; }
}
