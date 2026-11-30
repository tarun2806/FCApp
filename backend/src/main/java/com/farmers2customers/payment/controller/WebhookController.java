package com.farmers2customers.payment.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.payment.service.PaymentService;

/**
 * Public provider webhook ingress. Authentication is the provider signature
 * (verified in the service), not a user JWT — /api/v1/webhooks/** is
 * permitAll in SecurityConfig.
 */
@RestController
@RequestMapping("/api/v1/webhooks")
public class WebhookController {

    private final PaymentService paymentService;

    public WebhookController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/razorpay")
    public void razorpay(@RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
                         @RequestBody String rawBody) {
        paymentService.handleRazorpayWebhook(rawBody, signature, null);
    }
}
