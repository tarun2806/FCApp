package com.farmers2customers.order.controller;

import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.dto.OrderDetailDto;
import com.farmers2customers.order.dto.OrderPlacedDto;
import com.farmers2customers.order.dto.OrderSummaryDto;
import com.farmers2customers.order.service.OrderService;

/** Customer-facing order reads, cancellation and reorder. */
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    public record CancelRequest(String reason) {}

    public record ItemDecisionRequest(@jakarta.validation.constraints.NotBlank String decision) {}

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public Page<OrderSummaryDto> list(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @RequestParam(required = false) String status,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return orderService.list(principal.userId(), status, pageable);
    }

    @GetMapping("/{orderNumber}")
    public OrderDetailDto detail(@AuthenticationPrincipal AppUserPrincipal principal,
                                 @PathVariable String orderNumber) {
        return orderService.detail(principal.userId(), orderNumber);
    }

    @GetMapping("/{orderNumber}/payment")
    public OrderPlacedDto.PaymentInfo payment(@AuthenticationPrincipal AppUserPrincipal principal,
                                              @PathVariable String orderNumber) {
        return orderService.paymentResume(principal.userId(), orderNumber);
    }

    @PostMapping("/{orderNumber}/cancel")
    public ResponseEntity<OrderDetailDto> cancel(@AuthenticationPrincipal AppUserPrincipal principal,
                                                  @PathVariable String orderNumber,
                                                  @RequestBody(required = false) CancelRequest req) {
        return ResponseEntity.ok(orderService.cancel(principal.userId(), orderNumber,
                req == null ? null : req.reason()));
    }

    /** ORD-04: customer approves a proposed substitute or requests a refund. */
    @PostMapping("/{orderNumber}/items/{itemId}/decision")
    public OrderDetailDto itemDecision(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @PathVariable String orderNumber,
                                       @PathVariable Long itemId,
                                       @RequestBody ItemDecisionRequest req) {
        return orderService.decideSubstitution(principal.userId(), orderNumber, itemId, req.decision());
    }

    @PostMapping("/{orderNumber}/reorder")
    public Map<String, Object> reorder(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @PathVariable String orderNumber) {
        return orderService.reorder(principal.userId(), orderNumber);
    }
}
