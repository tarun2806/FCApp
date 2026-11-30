package com.farmers2customers.order.controller;

import java.math.BigDecimal;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.service.CouponService;

import jakarta.validation.constraints.NotBlank;

/** Customer-facing coupon validation / discount preview. */
@RestController
@RequestMapping("/api/v1/coupons")
public class CouponController {

    public record ValidateRequest(@NotBlank String code, Long storeId, BigDecimal cartSubtotal) {}

    private final CouponService couponService;

    public CouponController(CouponService couponService) {
        this.couponService = couponService;
    }

    @PostMapping("/validate")
    public CouponService.CouponValidation validate(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @org.springframework.web.bind.annotation.Valid @RequestBody ValidateRequest req) {
        return couponService.validate(req.code(), req.storeId(), req.cartSubtotal(),
                principal == null ? null : principal.userId());
    }
}
