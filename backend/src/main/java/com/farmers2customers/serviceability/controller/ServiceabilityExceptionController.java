package com.farmers2customers.serviceability.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.serviceability.entity.ServiceabilityException;
import com.farmers2customers.serviceability.service.ServiceabilityExceptionService;

/**
 * ORD-08 customer side: report an address rejected as unserviceable so ops
 * can triage it. Checkout also records these automatically on the
 * serviceability failure path.
 */
@RestController
@RequestMapping("/api/v1/serviceability")
public class ServiceabilityExceptionController {

    private final ServiceabilityExceptionService exceptionService;

    public ServiceabilityExceptionController(ServiceabilityExceptionService exceptionService) {
        this.exceptionService = exceptionService;
    }

    public record ExceptionRequest(Long addressId, Long storeId) {}

    @PostMapping("/exceptions")
    public ServiceabilityException report(@AuthenticationPrincipal AppUserPrincipal principal,
                                          @RequestBody ExceptionRequest req) {
        if (principal == null || req == null || req.addressId() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "addressId is required");
        }
        return exceptionService.record(principal.userId(), req.addressId(), req.storeId());
    }
}
