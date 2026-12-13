package com.farmers2customers.catalog.controller;

import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.farmers2customers.catalog.entity.ProductImport;
import com.farmers2customers.catalog.service.ImportService;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.security.AppUserPrincipal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/** Bulk CSV product import (contract §admin/imports). */
@RestController
@RequestMapping("/api/v1/admin/imports")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') "
        + "or hasRole('OUTLET_MANAGER') or hasRole('INVENTORY_STAFF')")
public class ImportController {

    private final ImportService importService;
    private final AuditService auditService;

    public ImportController(ImportService importService, AuditService auditService) {
        this.importService = importService;
        this.auditService = auditService;
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> template() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header("Content-Disposition", "attachment; filename=product-import-template.csv")
                .body(ImportService.TEMPLATE.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @GetMapping
    public PagedModel<ProductImport> history(@PageableDefault(size = 20) Pageable pageable) {
        // entity exposure acceptable: import rows carry no secrets
        return new PagedModel<>(importService.history(pageable));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("#storeId == null or @outletGuard.canAccess(authentication, #storeId)")
    public ResponseEntity<ProductImport> upload(@AuthenticationPrincipal AppUserPrincipal principal,
                                                @RequestParam("file") MultipartFile file,
                                                @RequestParam String mode,
                                                @RequestParam(required = false) Long storeId) {
        ProductImport imp = importService.upload(file, mode, storeId, principal.userId());
        auditService.recordChange(principal.userId(), "STAFF", "IMPORT_UPLOADED",
                "product_import", String.valueOf(imp.getId()), storeId, null, null, null);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(imp);
    }

    @GetMapping("/{id}")
    public Map<String, Object> preview(@PathVariable Long id) {
        return importService.preview(id);
    }

    @PostMapping("/{id}/apply")
    public Map<String, Object> apply(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @PathVariable Long id,
                                     @Valid @RequestBody ApplyRequest req) {
        Map<String, Object> result = importService.apply(id, req.mode(), Boolean.TRUE.equals(req.confirm()), principal.userId());
        auditService.recordChange(principal.userId(), "STAFF", "IMPORT_APPLIED",
                "product_import", String.valueOf(id), null, null, null, null);
        return result;
    }

    public record ApplyRequest(@NotBlank String mode, Boolean confirm) {}
}
