package com.farmers2customers.cart.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.cart.dto.WishlistItemDto;
import com.farmers2customers.cart.entity.WishlistItem;
import com.farmers2customers.cart.service.WishlistService;
import com.farmers2customers.common.security.AppUserPrincipal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Customer wishlist endpoints (contract §wishlist). */
@RestController
@RequestMapping("/api/v1/wishlist")
@PreAuthorize("isAuthenticated()")
public class WishlistController {

    private final WishlistService wishlistService;

    public WishlistController(WishlistService wishlistService) {
        this.wishlistService = wishlistService;
    }

    @GetMapping
    public List<WishlistItemDto> list(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @RequestParam(required = false) Long storeId) {
        return wishlistService.enrichedItems(principal.userId(), storeId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WishlistItem add(@AuthenticationPrincipal AppUserPrincipal principal,
                            @Valid @RequestBody AddRequest req) {
        return wishlistService.add(principal.userId(), req.productId());
    }

    @DeleteMapping("/items/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal AppUserPrincipal principal,
                       @PathVariable Long productId) {
        wishlistService.remove(principal.userId(), productId);
    }

    public record AddRequest(@NotNull Long productId) {}
}
