package com.farmers2customers.order.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.dto.CouponInput;
import com.farmers2customers.order.entity.Coupon;
import com.farmers2customers.order.service.CouponService;

import jakarta.validation.Valid;

/** Central coupon administration — marketing/finance scope, not outlet-scoped. */
@RestController
@RequestMapping("/api/v1/admin/coupons")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
public class AdminCouponController {

    private final CouponService couponService;
    private final AuditService auditService;

    public AdminCouponController(CouponService couponService, AuditService auditService) {
        this.couponService = couponService;
        this.auditService = auditService;
    }

    @GetMapping
    public Page<Coupon> list(@PageableDefault(size = 20) Pageable pageable) {
        return couponService.list(pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Coupon create(@AuthenticationPrincipal AppUserPrincipal principal,
                         @Valid @RequestBody CouponInput input) {
        Coupon created = couponService.create(input);
        auditService.record(new AuditService.AuditEntry(principal.userId(), "USER", "COUPON_CREATED",
                "coupon", String.valueOf(created.getId()), null, null, null, null));
        return created;
    }

    @PutMapping("/{id}")
    public Coupon update(@AuthenticationPrincipal AppUserPrincipal principal,
                         @PathVariable Long id, @Valid @RequestBody CouponInput input) {
        Coupon updated = couponService.update(id, input);
        auditService.record(new AuditService.AuditEntry(principal.userId(), "USER", "COUPON_UPDATED",
                "coupon", String.valueOf(id), null, null, null, null));
        return updated;
    }
}
