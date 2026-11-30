package com.farmers2customers.payment.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.payment.service.PaymentService;

import jakarta.validation.constraints.NotBlank;

/** Customer-facing payment operations (Razorpay checkout verification). */
@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    public record VerifyRequest(@NotBlank String razorpayOrderId,
                                @NotBlank String razorpayPaymentId,
                                @NotBlank String razorpaySignature) {}

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/razorpay/verify")
    public PaymentService.VerifyResult verifyRazorpay(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @org.springframework.web.bind.annotation.Valid @RequestBody VerifyRequest req) {
        return paymentService.verifyRazorpay(principal.userId(), req.razorpayOrderId(),
                req.razorpayPaymentId(), req.razorpaySignature());
    }
}
