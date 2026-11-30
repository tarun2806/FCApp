package com.farmers2customers.delivery.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.delivery.service.DeliveryService;

/**
 * Public delivery-provider webhook ingress. Authentication is the provider
 * signature verified inside the adapter; /api/v1/webhooks/** is permitAll.
 */
@RestController
@RequestMapping("/api/v1/webhooks/delivery")
public class DeliveryWebhookController {

    private final DeliveryService deliveryService;

    public DeliveryWebhookController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @PostMapping("/{providerCode}")
    public void webhook(@PathVariable String providerCode,
                        @RequestHeader Map<String, String> headers,
                        @RequestBody String rawBody) {
        deliveryService.handleWebhook(providerCode, rawBody, headers);
    }
}
