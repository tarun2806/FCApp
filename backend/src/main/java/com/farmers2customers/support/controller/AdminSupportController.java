package com.farmers2customers.support.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.support.entity.SupportTicket;
import com.farmers2customers.support.entity.SupportTicketMessage;
import com.farmers2customers.support.service.TicketService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/** Staff-facing support queue endpoints. */
@RestController
@RequestMapping("/api/v1/admin/support/tickets")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','SUPPORT_STAFF','ORDER_STAFF','OUTLET_MANAGER','BUSINESS_OWNER')")
public class AdminSupportController {

    private final TicketService ticketService;

    public AdminSupportController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    public record UpdateRequest(String status, Long assignedTo) {}
    public record ReplyRequest(@NotBlank String body) {}

    @GetMapping
    public Page<SupportTicket> queue(@RequestParam(required = false) String status,
                                     @RequestParam(required = false) Long assignedTo,
                                     @PageableDefault(size = 20) Pageable pageable) {
        return ticketService.staffQueue(status, assignedTo, pageable);
    }

    @GetMapping("/{id}")
    public TicketService.TicketView detail(@PathVariable Long id) {
        return ticketService.staffDetail(id);
    }

    @PutMapping("/{id}")
    public SupportTicket update(@PathVariable Long id, @Valid @RequestBody UpdateRequest req) {
        return ticketService.staffUpdate(id, req.status(), req.assignedTo());
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<SupportTicketMessage> reply(@AuthenticationPrincipal AppUserPrincipal principal,
                                                      @PathVariable Long id,
                                                      @Valid @RequestBody ReplyRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ticketService.staffReply(principal.userId(), id, req.body()));
    }
}
