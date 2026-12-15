package com.farmers2customers.support.controller;

import java.io.IOException;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.support.service.TicketService;
import com.farmers2customers.support.service.TicketService.MessageDto;
import com.farmers2customers.support.service.TicketService.TicketDetail;
import com.farmers2customers.support.service.TicketService.TicketListItem;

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

    /** OPS-47: unread badge — tickets with unread staff replies + total unread messages. */
    @GetMapping("/unread-summary")
    public java.util.Map<String, Long> unreadSummary(
            @AuthenticationPrincipal AppUserPrincipal principal) {
        long[] s = ticketService.customerUnreadSummary(principal.userId());
        return java.util.Map.of("tickets", s[0], "messages", s[1]);
    }

    @GetMapping
    public Page<TicketListItem> myTickets(@AuthenticationPrincipal AppUserPrincipal principal,
                                          @PageableDefault(size = 20) Pageable pageable) {
        return ticketService.myTickets(principal.userId(), pageable);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TicketDetail> create(@AuthenticationPrincipal AppUserPrincipal principal,
                                               @Valid @RequestBody CreateRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.create(
                principal.userId(), req.category(), req.subject(), req.description(),
                req.orderId(), null, null, null));
    }

    /** Multipart variant — fields plus an optional image attachment. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<TicketDetail> createMultipart(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam String category,
            @RequestParam @Size(max = 200) String subject,
            @RequestParam String description,
            @RequestParam(required = false) Long orderId,
            @RequestPart(value = "file", required = false) MultipartFile file) throws IOException {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.create(
                principal.userId(), category, subject, description, orderId,
                file == null ? null : file.getBytes(),
                file == null ? null : file.getOriginalFilename(),
                file == null ? null : file.getContentType()));
    }

    @GetMapping("/{id}")
    public TicketDetail detail(@AuthenticationPrincipal AppUserPrincipal principal,
                               @PathVariable Long id) {
        return ticketService.myTicket(principal.userId(), id);
    }

    /** Incremental poll: messages after the given id cursor. */
    @GetMapping("/{id}/messages")
    public List<MessageDto> messages(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @PathVariable Long id,
                                     @RequestParam(defaultValue = "0") long afterId) {
        return ticketService.myMessagesAfter(principal.userId(), id, afterId);
    }

    @PostMapping(value = "/{id}/messages", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<MessageDto> reply(@AuthenticationPrincipal AppUserPrincipal principal,
                                            @PathVariable Long id,
                                            @Valid @RequestBody ReplyRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.reply(
                principal.userId(), id, req.body(), null, null, null));
    }

    @PostMapping(value = "/{id}/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MessageDto> replyMultipart(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long id,
            @RequestParam String body,
            @RequestPart(value = "file", required = false) MultipartFile file) throws IOException {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.reply(
                principal.userId(), id, body,
                file == null ? null : file.getBytes(),
                file == null ? null : file.getOriginalFilename(),
                file == null ? null : file.getContentType()));
    }

    @PostMapping("/{id}/reopen")
    public TicketDetail reopen(@AuthenticationPrincipal AppUserPrincipal principal,
                               @PathVariable Long id) {
        return ticketService.reopen(principal.userId(), id);
    }
}
