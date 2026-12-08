package com.farmers2customers.order.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.order.dto.OrderFeedbackSubmission;
import com.farmers2customers.order.dto.OrderFeedbackView;
import com.farmers2customers.order.service.DeliveryFeedbackService;

import jakarta.validation.Valid;

/**
 * Public delivery-feedback endpoints. Access is authorized by the unguessable
 * expiring token in the emailed link — no session required.
 */
@RestController
@RequestMapping("/api/v1/feedback")
public class OrderFeedbackController {

    private final DeliveryFeedbackService deliveryFeedbackService;

    public OrderFeedbackController(DeliveryFeedbackService deliveryFeedbackService) {
        this.deliveryFeedbackService = deliveryFeedbackService;
    }

    @GetMapping("/{token}")
    public OrderFeedbackView view(@PathVariable String token) {
        return deliveryFeedbackService.viewForToken(token);
    }

    @PostMapping("/{token}")
    public java.util.Map<String, Object> submit(@PathVariable String token,
                                                @Valid @RequestBody OrderFeedbackSubmission req) {
        deliveryFeedbackService.submitFeedback(token, req.rating(), req.comment());
        return java.util.Map.of("submitted", true);
    }
}
