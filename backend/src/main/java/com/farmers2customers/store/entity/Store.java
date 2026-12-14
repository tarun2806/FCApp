package com.farmers2customers.store.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "stores")
public class Store {

    public enum Status { DRAFT, ACTIVE, PAUSED, CLOSED, INACTIVE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.DRAFT;

    @Column(name = "address_line1", length = 255)
    private String addressLine1;

    @Column(name = "address_line2", length = 255)
    private String addressLine2;

    @Column(length = 150)
    private String area;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(length = 100)
    private String state;

    @Column(length = 10)
    private String pincode;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal longitude;

    /**
     * True only after an authorized admin confirms the exact physical
     * location via the map picker. Coordinates set through address search,
     * geocoding or typed form fields stay provisional (false) until then.
     */
    @Column(name = "location_confirmed", nullable = false)
    private boolean locationConfirmed = false;

    @Column(name = "location_confirmed_at")
    private Instant locationConfirmedAt;

    @Column(name = "location_confirmed_by")
    private Long locationConfirmedBy;

    @Column(length = 20)
    private String phone;

    @Column(name = "accepts_orders", nullable = false)
    private boolean acceptsOrders = false;

    /** Admin-supplied reason while the outlet is offline (acceptsOrders=false). */
    @Column(name = "offline_reason", length = 255)
    private String offlineReason;

    /** Optional expected reopening time while offline. */
    @Column(name = "offline_until")
    private Instant offlineUntil;

    @Column(name = "operating_changed_by")
    private Long operatingChangedBy;

    @Column(name = "operating_changed_at")
    private Instant operatingChangedAt;

    /**
     * Who last changed {@code acceptsOrders}: {@code MANUAL} (staff override)
     * or {@code SCHEDULE} (automated operating-hours sweep). Null means the
     * flag was never explicitly set. The schedule sweep only auto-transitions
     * outlets whose last change is not a still-active manual override.
     */
    @Column(name = "operating_source", length = 20)
    private String operatingSource;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Store() {}

    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String v) { code = v; }
    public String getName() { return name; }
    public void setName(String v) { name = v; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getAddressLine1() { return addressLine1; }
    public void setAddressLine1(String v) { addressLine1 = v; }
    public String getAddressLine2() { return addressLine2; }
    public void setAddressLine2(String v) { addressLine2 = v; }
    public String getArea() { return area; }
    public void setArea(String v) { area = v; }
    public String getCity() { return city; }
    public void setCity(String v) { city = v; }
    public String getState() { return state; }
    public void setState(String v) { state = v; }
    public String getPincode() { return pincode; }
    public void setPincode(String v) { pincode = v; }
    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal v) { latitude = v; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal v) { longitude = v; }
    public boolean isLocationConfirmed() { return locationConfirmed; }
    public void setLocationConfirmed(boolean v) { locationConfirmed = v; }
    public Instant getLocationConfirmedAt() { return locationConfirmedAt; }
    public void setLocationConfirmedAt(Instant v) { locationConfirmedAt = v; }
    public Long getLocationConfirmedBy() { return locationConfirmedBy; }
    public void setLocationConfirmedBy(Long v) { locationConfirmedBy = v; }
    public Long getVersion() { return version; }
    public String getPhone() { return phone; }
    public void setPhone(String v) { phone = v; }
    public boolean isAcceptsOrders() { return acceptsOrders; }
    public void setAcceptsOrders(boolean acceptsOrders) { this.acceptsOrders = acceptsOrders; }
    public String getOfflineReason() { return offlineReason; }
    public void setOfflineReason(String v) { offlineReason = v; }
    public Instant getOfflineUntil() { return offlineUntil; }
    public void setOfflineUntil(Instant v) { offlineUntil = v; }
    public Long getOperatingChangedBy() { return operatingChangedBy; }
    public void setOperatingChangedBy(Long v) { operatingChangedBy = v; }
    public Instant getOperatingChangedAt() { return operatingChangedAt; }
    public void setOperatingChangedAt(Instant v) { operatingChangedAt = v; }
    public String getOperatingSource() { return operatingSource; }
    public void setOperatingSource(String v) { operatingSource = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public static Store create(String code, String name, String city) {
        Store s = new Store();
        s.code = code;
        s.name = name;
        s.city = city;
        return s;
    }
}
