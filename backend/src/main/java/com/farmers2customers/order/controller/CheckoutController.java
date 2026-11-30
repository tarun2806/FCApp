package com.farmers2customers.order.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.dto.CheckoutQuoteDto;
import com.farmers2customers.order.dto.CheckoutRequestDto;
import com.farmers2customers.order.dto.OrderPlacedDto;
import com.farmers2customers.order.service.CheckoutService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/checkout")
public class CheckoutController {

    private final CheckoutService checkoutService;

    public CheckoutController(CheckoutService checkoutService) {
        this.checkoutService = checkoutService;
    }

    @PostMapping("/quote")
    public CheckoutQuoteDto quote(@AuthenticationPrincipal AppUserPrincipal principal,
                                  @Valid @RequestBody CheckoutRequestDto req) {
        return checkoutService.quote(principal.userId(), req);
    }

    @PostMapping("/place")
    public org.springframework.http.ResponseEntity<OrderPlacedDto> place(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @Valid @RequestBody CheckoutRequestDto req,
            @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        try {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                    .body(checkoutService.place(principal.userId(), req, idemKey));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            // Concurrent duplicate Idempotency-Key: the unique constraint on
            // orders.idempotency_key rejected the loser — return the winner's order.
            if (idemKey == null || idemKey.isBlank()) throw e;
            try {
                return org.springframework.http.ResponseEntity.ok()
                        .body(checkoutService.replay(principal.userId(), idemKey));
            } catch (com.farmers2customers.common.error.ApiException ae) {
                throw ae; // wrong-user key or genuine miss — proper API error
            } catch (RuntimeException replayFailure) {
                throw e; // unrelated integrity violation — surface the original error
            }
        }
    }
}
