package com.farmers2customers.support.controller;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.support.entity.SupportTicket;
import com.farmers2customers.support.entity.SupportTicketMessage;
import com.farmers2customers.support.service.TicketService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Customer-facing support ticket endpoints. */
@RestController
@RequestMapping("/api/v1/support/tickets")
public class SupportController {

    private final TicketService ticketService;

    public SupportController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    public record CreateRequest(@NotBlank String category, @NotBlank @Size(max = 200) String subject,
                                @NotBlank String description, Long orderId) {}
    public record ReplyRequest(@NotBlank String body) {}

    @GetMapping
    public Page<SupportTicket> myTickets(@AuthenticationPrincipal AppUserPrincipal principal,
                                         @PageableDefault(size = 20) Pageable pageable) {
        return ticketService.myTickets(principal.userId(), pageable);
    }

    @PostMapping
    public ResponseEntity<TicketService.TicketView> create(@AuthenticationPrincipal AppUserPrincipal principal,
                                                           @Valid @RequestBody CreateRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ticketService.create(principal.userId(), req.category(), req.subject(), req.description(), req.orderId()));
    }

    @GetMapping("/{id}")
    public TicketService.TicketView detail(@AuthenticationPrincipal AppUserPrincipal principal,
                                           @PathVariable Long id) {
        return ticketService.myTicket(principal.userId(), id);
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<SupportTicketMessage> reply(@AuthenticationPrincipal AppUserPrincipal principal,
                                                      @PathVariable Long id,
                                                      @Valid @RequestBody ReplyRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ticketService.reply(principal.userId(), id, req.body()));
    }
}
