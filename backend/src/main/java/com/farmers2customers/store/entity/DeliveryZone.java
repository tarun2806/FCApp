package com.farmers2customers.store.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A named polygon delivery boundary for one outlet. {@code boundaryJson} is a
 * GeoJSON Polygon: {"type":"Polygon","coordinates":[[[lng,lat],...]]} with a
 * closed outer ring. Validated on write by {@code DeliveryZoneService};
 * coverage is evaluated with point-in-polygon in {@code StoreDiscoveryService}.
 */
@Entity
@Table(name = "delivery_zones")
public class DeliveryZone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "boundary_type", nullable = false, length = 20)
    private String boundaryType = "POLYGON";

    @Column(name = "boundary_json", nullable = false, columnDefinition = "JSON")
    private String boundaryJson;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private int priority = 0;

    @Column(name = "created_by")
    private Long createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DeliveryZone() {}

    public static DeliveryZone polygon(Long storeId, String name, String boundaryJson,
                                       boolean active, int priority, Long createdBy) {
        DeliveryZone z = new DeliveryZone();
        z.storeId = storeId;
        z.name = name;
        z.boundaryJson = boundaryJson;
        z.active = active;
        z.priority = priority;
        z.createdBy = createdBy;
        return z;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public String getName() { return name; }
    public String getBoundaryType() { return boundaryType; }
    public String getBoundaryJson() { return boundaryJson; }
    public boolean isActive() { return active; }
    public int getPriority() { return priority; }
    public Long getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void update(String name, String boundaryJson, boolean active, int priority) {
        this.name = name;
        this.boundaryJson = boundaryJson;
        this.active = active;
        this.priority = priority;
    }

    public void setActive(boolean v) { this.active = v; }
}
