package com.farmers2customers.serviceability.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.serviceability.entity.ServiceabilityException;
import com.farmers2customers.serviceability.service.ServiceabilityExceptionService;

/**
 * ORD-08 ops side: platform-scoped triage queue for serviceability
 * exceptions. Resolution is backend-recorded with actor + note.
 */
@RestController
@RequestMapping("/api/v1/admin/serviceability/exceptions")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
public class AdminServiceabilityController {

    private final ServiceabilityExceptionService exceptionService;

    public AdminServiceabilityController(ServiceabilityExceptionService exceptionService) {
        this.exceptionService = exceptionService;
    }

    public record ResolutionRequest(String note) {}

    @GetMapping
    public List<ServiceabilityException> list(@RequestParam(required = false) String status) {
        return exceptionService.list(status);
    }

    @PostMapping("/{id}/resolve")
    public ServiceabilityException resolve(@PathVariable Long id,
                                           @RequestBody(required = false) ResolutionRequest req,
                                           @AuthenticationPrincipal AppUserPrincipal principal) {
        return exceptionService.resolve(id, principal.userId(), req == null ? null : req.note());
    }

    @PostMapping("/{id}/decline")
    public ServiceabilityException decline(@PathVariable Long id,
                                           @RequestBody(required = false) ResolutionRequest req,
                                           @AuthenticationPrincipal AppUserPrincipal principal) {
        return exceptionService.decline(id, principal.userId(), req == null ? null : req.note());
    }
}
