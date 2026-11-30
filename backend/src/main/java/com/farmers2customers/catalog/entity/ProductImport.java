package com.farmers2customers.catalog.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "product_imports")
public class ProductImport {

    public enum Status { PENDING, PROCESSING, COMPLETED, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "total_rows")
    private Integer totalRows;

    @Column(name = "success_rows")
    private Integer successRows;

    @Column(name = "failed_rows")
    private Integer failedRows;

    @Column(name = "preview_json", columnDefinition = "LONGTEXT")
    private String previewJson;

    @Column(name = "error_report_url", length = 500)
    private String errorReportUrl;

    @Column(name = "created_by")
    private Long createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected ProductImport() {}

    public static ProductImport of(String fileName, Long createdBy) {
        ProductImport i = new ProductImport();
        i.fileName = fileName;
        i.createdBy = createdBy;
        return i;
    }

    public Long getId() { return id; }
    public String getFileName() { return fileName; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public Integer getTotalRows() { return totalRows; }
    public void setTotalRows(Integer v) { totalRows = v; }
    public Integer getSuccessRows() { return successRows; }
    public void setSuccessRows(Integer v) { successRows = v; }
    public Integer getFailedRows() { return failedRows; }
    public void setFailedRows(Integer v) { failedRows = v; }
    public String getPreviewJson() { return previewJson; }
    public void setPreviewJson(String v) { previewJson = v; }
    public String getErrorReportUrl() { return errorReportUrl; }
    public void setErrorReportUrl(String v) { errorReportUrl = v; }
    public Long getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant v) { completedAt = v; }
}
