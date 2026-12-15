package com.farmers2customers.support.controller;

import java.io.IOException;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.support.entity.SupportTicket;
import com.farmers2customers.support.service.TicketService;
import com.farmers2customers.support.service.TicketService.MessageDto;
import com.farmers2customers.support.service.TicketService.TicketDetail;
import com.farmers2customers.support.service.TicketService.TicketListItem;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/** Staff-facing support inbox endpoints. */
@RestController
@RequestMapping("/api/v1/admin/support/tickets")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','SUPPORT_STAFF','SUPPORT_AGENT','ORDER_STAFF','OUTLET_MANAGER','BUSINESS_OWNER')")
public class AdminSupportController {

    private final TicketService ticketService;
    private final AuditService auditService;

    public AdminSupportController(TicketService ticketService, AuditService auditService) {
        this.ticketService = ticketService;
        this.auditService = auditService;
    }

    public record UpdateRequest(String status, String priority, Long assignedTo) {}
    public record ReplyRequest(@NotBlank String body) {}
    public record NoteRequest(@NotBlank String body) {}

    /** OPS-47: staff unread badge over the caller's ticket scope. */
    @GetMapping("/unread-summary")
    public java.util.Map<String, Long> unreadSummary(
            @AuthenticationPrincipal AppUserPrincipal principal) {
        long[] s = ticketService.staffUnreadSummary(principal);
        return java.util.Map.of("tickets", s[0], "messages", s[1]);
    }

    @GetMapping
    public Page<TicketListItem> queue(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @RequestParam(required = false) String status,
                                      @RequestParam(required = false) String category,
                                      @RequestParam(required = false) String priority,
                                      @RequestParam(required = false) Long storeId,
                                      @RequestParam(required = false) Long assignedTo,
                                      @RequestParam(defaultValue = "false") boolean unassignedOnly,
                                      @RequestParam(required = false) String search,
                                      @PageableDefault(size = 20) Pageable pageable) {
        return ticketService.staffQueue(principal, status, category, priority, storeId,
                assignedTo, unassignedOnly, search, pageable);
    }

    @GetMapping("/{id}")
    public TicketDetail detail(@AuthenticationPrincipal AppUserPrincipal principal,
                               @PathVariable Long id) {
        return ticketService.staffDetail(principal, id);
    }

    /** Incremental poll for the open conversation (includes internal notes). */
    @GetMapping("/{id}/messages")
    public List<MessageDto> messages(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @PathVariable Long id,
                                     @RequestParam(defaultValue = "0") long afterId) {
        return ticketService.staffMessagesAfter(principal, id, afterId);
    }

    @PutMapping("/{id}")
    public SupportTicket update(@AuthenticationPrincipal AppUserPrincipal principal,
                                @PathVariable Long id,
                                @Valid @RequestBody UpdateRequest req) {
        SupportTicket updated = ticketService.staffUpdate(principal, id, req.status(), req.priority(), req.assignedTo());
        auditService.recordChange(principal.userId(), "STAFF", "SUPPORT_TICKET_UPDATED",
                "support_ticket", String.valueOf(id), updated.getStoreId(), null, null, null);
        return updated;
    }

    @PostMapping(value = "/{id}/messages", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<MessageDto> reply(@AuthenticationPrincipal AppUserPrincipal principal,
                                            @PathVariable Long id,
                                            @Valid @RequestBody ReplyRequest req) {
        MessageDto reply = ticketService.staffReply(
                principal, id, req.body(), null, null, null);
        auditService.recordChange(principal.userId(), "STAFF", "SUPPORT_REPLIED",
                "support_ticket", String.valueOf(id), null, null, null, null);
        return ResponseEntity.status(HttpStatus.CREATED).body(reply);
    }

    @PostMapping(value = "/{id}/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MessageDto> replyMultipart(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long id,
            @RequestParam String body,
            @RequestPart(value = "file", required = false) MultipartFile file) throws IOException {
        MessageDto reply = ticketService.staffReply(principal, id, body,
                file == null ? null : file.getBytes(),
                file == null ? null : file.getOriginalFilename(),
                file == null ? null : file.getContentType());
        auditService.recordChange(principal.userId(), "STAFF", "SUPPORT_REPLIED",
                "support_ticket", String.valueOf(id), null, null, null, null);
        return ResponseEntity.status(HttpStatus.CREATED).body(reply);
    }

    /** Internal note — staff-only, never returned to the customer. */
    @PostMapping("/{id}/notes")
    public ResponseEntity<MessageDto> note(@AuthenticationPrincipal AppUserPrincipal principal,
                                           @PathVariable Long id,
                                           @Valid @RequestBody NoteRequest req) {
        MessageDto note = ticketService.staffNote(principal, id, req.body());
        auditService.recordChange(principal.userId(), "STAFF", "SUPPORT_NOTE_ADDED",
                "support_ticket", String.valueOf(id), null, null, null, null);
        return ResponseEntity.status(HttpStatus.CREATED).body(note);
    }
}
