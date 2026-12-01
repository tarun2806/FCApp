package com.farmers2customers.notification.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.notification.entity.DeviceToken;
import com.farmers2customers.notification.entity.Notification;
import com.farmers2customers.notification.service.NotificationService;

import jakarta.validation.constraints.NotBlank;

/** Customer notification centre + push device registration. */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    public record DeviceRequest(@NotBlank String platform, @NotBlank String token) {}

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public Page<Notification> list(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @RequestParam(defaultValue = "false") boolean unread,
                                   @PageableDefault(size = 20) Pageable pageable) {
        return notificationService.listForUser(principal.userId(), unread, pageable);
    }

    @PostMapping("/{id}/read")
    public Notification markRead(@AuthenticationPrincipal AppUserPrincipal principal,
                                 @PathVariable Long id) {
        return notificationService.markRead(principal.userId(), id);
    }

    @PostMapping("/devices")
    public ResponseEntity<DeviceToken> registerDevice(@AuthenticationPrincipal AppUserPrincipal principal,
                                                      @RequestBody DeviceRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(notificationService.registerDevice(principal.userId(), req.platform(), req.token()));
    }

    @DeleteMapping("/devices/{token}")
    public ResponseEntity<Void> unregisterDevice(@AuthenticationPrincipal AppUserPrincipal principal,
                                                 @PathVariable String token) {
        notificationService.unregisterDevice(principal.userId(), token);
        return ResponseEntity.noContent().build();
    }
}
