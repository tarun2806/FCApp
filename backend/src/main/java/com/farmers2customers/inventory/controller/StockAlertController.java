package com.farmers2customers.inventory.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.inventory.entity.StockSubscription;
import com.farmers2customers.inventory.repository.StockSubscriptionRepository;

/**
 * Customer back-in-stock subscriptions (INV-15). Subscribe/unsubscribe is
 * idempotent; notifications fire only on a genuine sellable-stock transition
 * and respect {@code unsubscribed_at}.
 */
@RestController
@RequestMapping("/api/v1/stock-alerts")
public class StockAlertController {

    private final StockSubscriptionRepository subscriptionRepository;
    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;

    public StockAlertController(StockSubscriptionRepository subscriptionRepository,
                                ProductRepository productRepository,
                                StoreRepository storeRepository) {
        this.subscriptionRepository = subscriptionRepository;
        this.productRepository = productRepository;
        this.storeRepository = storeRepository;
    }

    public record SubscribeRequest(Long storeId, Long productId, Long variantId) {}

    @PostMapping
    public StockSubscription subscribe(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @RequestBody SubscribeRequest req) {
        Long userId = principal.userId();
        if (req.storeId() == null || req.productId() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "storeId and productId are required");
        }
        storeRepository.findById(req.storeId())
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Store not found"));
        productRepository.findById(req.productId())
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
        StockSubscription sub = subscriptionRepository
                .findFor(userId, req.storeId(), req.productId(), req.variantId())
                .orElseGet(() -> StockSubscription.of(userId, req.storeId(), req.productId(), req.variantId()));
        sub.resubscribe();
        return subscriptionRepository.save(sub);
    }

    @DeleteMapping("/{subscriptionId}")
    public StockSubscription unsubscribe(@AuthenticationPrincipal AppUserPrincipal principal,
                                         @PathVariable Long subscriptionId) {
        StockSubscription sub = subscriptionRepository.findById(subscriptionId)
                .filter(s -> s.getUserId().equals(principal.userId()))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Subscription not found"));
        sub.unsubscribe();
        return subscriptionRepository.save(sub);
    }

    @GetMapping
    public List<StockSubscription> mine(@AuthenticationPrincipal AppUserPrincipal principal) {
        return subscriptionRepository.findByUserId(principal.userId());
    }
}
