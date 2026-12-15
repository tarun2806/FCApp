package com.farmers2customers.support.service;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.farmers2customers.common.event.DomainEvents;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.catalog.service.ImageStorageService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.event.SupportReplyEvent;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.common.security.RateLimiter;
import com.farmers2customers.notification.service.NotificationService;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.support.entity.SupportTicket;
import com.farmers2customers.support.entity.SupportTicketMessage;
import com.farmers2customers.support.entity.SupportTicketStatusHistory;
import com.farmers2customers.support.repository.SupportTicketMessageRepository;
import com.farmers2customers.support.repository.SupportTicketRepository;
import com.farmers2customers.support.repository.SupportTicketStatusHistoryRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;

/** Support tickets: customer-facing lifecycle plus staff queue/reply.
 *  Statuses follow an explicit state machine recorded in
 *  {@code support_ticket_status_history}; read cursors on each message drive
 *  unread badges on both sides. */
@Service
@Transactional
public class TicketService {

    public static final Set<String> CATEGORIES = Set.of(
            "ORDER", "MISSING_ITEM", "WRONG_PRODUCT", "DAMAGED_PRODUCT",
            "DELIVERY_DELAY", "PAYMENT", "REFUND", "PRODUCT_QUALITY",
            "ACCOUNT", "OTHER");
    /** Legacy categories remain accepted for backward compatibility. */
    private static final Set<String> LEGACY_CATEGORIES =
            Set.of("DELIVERY");
    public static final Set<String> STATUSES = Set.of(
            "OPEN", "IN_PROGRESS", "WAITING_FOR_CUSTOMER", "RESOLVED", "CLOSED");
    public static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH", "URGENT");

    private static final Set<String> STAFF_ROLES = Set.of("SUPPORT_STAFF", "SUPER_ADMIN");
    private static final int MSG_RATE_LIMIT = 30;
    private static final int MSG_RATE_WINDOW_SECONDS = 60;

    private final SupportTicketRepository ticketRepository;
    private final SupportTicketMessageRepository messageRepository;
    private final SupportTicketStatusHistoryRepository historyRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final StoreUserRepository storeUserRepository;
    private final NotificationService notificationService;
    private final RateLimiter rateLimiter;
    private final ImageStorageService imageStorage;
    private final DomainEvents events;
    private final SupportRoutingService routingService;

    public TicketService(SupportTicketRepository ticketRepository,
                         SupportTicketMessageRepository messageRepository,
                         SupportTicketStatusHistoryRepository historyRepository,
                         OrderRepository orderRepository,
                         UserRepository userRepository,
                         StoreRepository storeRepository,
                         StoreUserRepository storeUserRepository,
                         NotificationService notificationService,
                         RateLimiter rateLimiter,
                         ImageStorageService imageStorage,
                         DomainEvents events,
                         SupportRoutingService routingService) {
        this.ticketRepository = ticketRepository;
        this.messageRepository = messageRepository;
        this.historyRepository = historyRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.storeUserRepository = storeUserRepository;
        this.notificationService = notificationService;
        this.rateLimiter = rateLimiter;
        this.imageStorage = imageStorage;
        this.events = events;
        this.routingService = routingService;
    }

    // ---------- customer ----------

    @Transactional(readOnly = true)
    public Page<TicketListItem> myTickets(Long userId, Pageable pageable) {
        Page<SupportTicket> page = ticketRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        Map<Long, Long> unread = unreadForCustomer(page.getContent());
        return page.map(t -> toListItem(t, unread));
    }

    public TicketDetail create(Long userId, String category, String subject,
                               String description, Long orderId,
                               byte[] attachment, String attachmentName, String attachmentType) {
        String cat = normalizeCategory(category);
        validateSubject(subject);
        if (description == null || description.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "description is required");
        }
        Long storeId = null;
        if (orderId != null) {
            Order order = orderRepository.findByIdAndUserId(orderId, userId)
                    .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order not found"));
            storeId = order.getStoreId();
        }
        SupportTicket t = SupportTicket.of(userId, orderId, storeId, subject.trim(), cat, "NORMAL");
        t.setTicketNumber("PENDING-" + java.util.UUID.randomUUID().toString().substring(0, 8));
        // OPS-45: category/priority auto-routing before the ticket is visible.
        String routingNote = routingService.route(t);
        t = ticketRepository.save(t);
        t.setTicketNumber(ticketNumber(t.getId()));
        t = ticketRepository.save(t);
        historyRepository.save(SupportTicketStatusHistory.of(
                t.getId(), null, "OPEN", userId, SupportTicketStatusHistory.ACTOR_CUSTOMER,
                routingNote == null ? null : "routed: " + routingNote));
        SupportTicketMessage m = SupportTicketMessage.of(t.getId(), userId, false, description.trim());
        m = messageRepository.save(m);
        applyAttachment(m, attachment, attachmentName, attachmentType);
        t.setLastMessageAt(Instant.now());
        ticketRepository.save(t);
        notifyStaffNewTicket(t);
        return detailOf(t, true);
    }

    /** Customer views a ticket — marks staff messages as read. */
    public TicketDetail myTicket(Long userId, Long ticketId) {
        SupportTicket t = ownedTicket(userId, ticketId);
        markCustomerRead(t.getId());
        return detailOf(t, false);
    }

    /** Incremental poll for the open conversation. */
    @Transactional(readOnly = true)
    public List<MessageDto> myMessagesAfter(Long userId, Long ticketId, long afterId) {
        SupportTicket t = ownedTicket(userId, ticketId);
        return messageRepository.findAfterId(t.getId(), afterId).stream()
                .filter(m -> !m.isInternalNote())
                .map(MessageDto::of)
                .toList();
    }

    public MessageDto reply(Long userId, Long ticketId, String body,
                            byte[] attachment, String attachmentName, String attachmentType) {
        SupportTicket t = ownedTicket(userId, ticketId);
        checkOpenForCustomer(t);
        checkRateLimit("support:" + userId);
        validateBody(body);
        Instant now = Instant.now();
        String previous = t.getStatus();
        if ("RESOLVED".equals(previous)) {
            transition(t, "OPEN", userId, SupportTicketStatusHistory.ACTOR_CUSTOMER,
                    "Customer replied to a resolved ticket");
        } else if ("WAITING_FOR_CUSTOMER".equals(previous)) {
            transition(t, "IN_PROGRESS", userId, SupportTicketStatusHistory.ACTOR_CUSTOMER,
                    "Customer responded");
        }
        SupportTicketMessage m = SupportTicketMessage.of(t.getId(), userId, false, body.trim());
        m = messageRepository.save(m);
        applyAttachment(m, attachment, attachmentName, attachmentType);
        t.setLastMessageAt(now);
        ticketRepository.save(t);
        notifyStaffReply(t, userId);
        return MessageDto.of(m);
    }

    /** Reopen a RESOLVED ticket. CLOSED tickets follow the policy: they must be
     *  reopened by staff. */
    public TicketDetail reopen(Long userId, Long ticketId) {
        SupportTicket t = ownedTicket(userId, ticketId);
        if (!"RESOLVED".equals(t.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Only resolved tickets can be reopened (status: " + t.getStatus() + ")");
        }
        transition(t, "OPEN", userId, SupportTicketStatusHistory.ACTOR_CUSTOMER, "Ticket reopened by customer");
        ticketRepository.save(t);
        notifyStaffNewTicket(t);
        return detailOf(t, false);
    }

    private SupportTicket ownedTicket(Long userId, Long ticketId) {
        return ticketRepository.findByIdAndUserId(ticketId, userId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Ticket not found"));
    }

    private void checkOpenForCustomer(SupportTicket t) {
        if ("CLOSED".equals(t.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "This ticket is closed. Please raise a new ticket if you need further help.");
        }
    }

    // ---------- staff ----------

    @Transactional(readOnly = true)
    public Page<TicketListItem> staffQueue(AppUserPrincipal principal, String status, String category,
                                           String priority, Long storeId, Long assignedTo,
                                           boolean unassignedOnly, String search, Pageable pageable) {
        String st = normalizeStatus(status);
        String cat = category == null || category.isBlank() ? null : category.toUpperCase();
        if (cat != null && !CATEGORIES.contains(cat) && !LEGACY_CATEGORIES.contains(cat)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown category: " + category);
        }
        String pr = priority == null || priority.isBlank() ? null : priority.toUpperCase();
        if (pr != null && !PRIORITIES.contains(pr)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown priority: " + priority);
        }
        // SUPER_ADMIN, BUSINESS_OWNER, and SUPPORT_STAFF have business-wide access;
        // outlet-scoped roles (OUTLET_MANAGER, ORDER_STAFF, SUPPORT_AGENT) only see
        // tickets assigned to them or linked to their assigned stores (not unlinked null-store tickets).
        boolean scopeAll = principal.hasRole("SUPER_ADMIN")
                || principal.hasRole("BUSINESS_OWNER")
                || principal.hasRole("SUPPORT_STAFF");
        List<Long> scopeStoreIds = scopeStoreIds(principal.userId());
        if (!scopeAll && scopeStoreIds.isEmpty()) scopeStoreIds = List.of(-1L);
        Page<SupportTicket> page = ticketRepository.staffQueue(
                st, cat, pr, storeId, assignedTo, unassignedOnly,
                scopeAll, principal.userId(), scopeStoreIds,
                search == null || search.isBlank() ? null : search.trim(), pageable);
        Map<Long, Long> unread = unreadForStaff(page.getContent());
        return page.map(t -> toListItem(t, unread));
    }

    /** Staff views a ticket — marks customer messages as read and includes
     *  internal notes and status history. */
    public TicketDetail staffDetail(AppUserPrincipal principal, Long ticketId) {
        SupportTicket t = staffTicket(principal, ticketId);
        markStaffRead(t.getId());
        return detailOf(t, true);
    }

    @Transactional(readOnly = true)
    public List<MessageDto> staffMessagesAfter(AppUserPrincipal principal, Long ticketId, long afterId) {
        SupportTicket t = staffTicket(principal, ticketId);
        return messageRepository.findAfterId(t.getId(), afterId).stream()
                .map(MessageDto::of)
                .toList();
    }

    public SupportTicket staffUpdate(AppUserPrincipal principal, Long ticketId, String status,
                                     String priority, Long assignedTo) {
        SupportTicket t = staffTicket(principal, ticketId);
        String st = normalizeStatus(status);
        if (st != null) {
            transition(t, st, principal.userId(), SupportTicketStatusHistory.ACTOR_STAFF, null);
        }
        if (priority != null) {
            String pr = priority.toUpperCase();
            if (!PRIORITIES.contains(pr)) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown priority: " + priority);
            }
            t.setPriority(pr);
        }
        if (assignedTo != null) {
            userRepository.findById(assignedTo)
                    .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Assignee not found"));
            t.setAssignedTo(assignedTo);
        }
        return ticketRepository.save(t);
    }

    public MessageDto staffReply(AppUserPrincipal principal, Long ticketId, String body,
                                 byte[] attachment, String attachmentName, String attachmentType) {
        SupportTicket t = staffTicket(principal, ticketId);
        if ("CLOSED".equals(t.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Ticket is closed — reopen it before replying");
        }
        checkRateLimit("support-staff:" + principal.userId());
        validateBody(body);
        Instant now = Instant.now();
        if ("OPEN".equals(t.getStatus()) || "RESOLVED".equals(t.getStatus())) {
            transition(t, "IN_PROGRESS", principal.userId(), SupportTicketStatusHistory.ACTOR_STAFF,
                    "Support replied");
        }
        SupportTicketMessage m = SupportTicketMessage.of(t.getId(), principal.userId(), true, body.trim());
        m = messageRepository.save(m);
        applyAttachment(m, attachment, attachmentName, attachmentType);
        if (t.getFirstStaffReplyAt() == null) {
            t.setFirstStaffReplyAt(now); // OPS-46: closes the first-response SLA
        }
        t.setLastMessageAt(now);
        ticketRepository.save(t);
        // OPS-47: support replies respect the customer's support-updates pref.
        userRepository.findById(t.getUserId()).ifPresent(customer -> {
            if (customer.isNotifySupportUpdates()) {
                notificationService.notifyUser(t.getUserId(), "SUPPORT_REPLY",
                        "New reply on your ticket " + t.getTicketNumber(),
                        t.getSubject(), "{\"ticketId\":" + t.getId() + "}");
            }
        });
        events.emit(new SupportReplyEvent(t.getUserId(), t.getId()),
                "TICKET", String.valueOf(t.getId()));
        return MessageDto.of(m);
    }

    /** Internal staff note — never exposed to the customer. */
    public MessageDto staffNote(AppUserPrincipal principal, Long ticketId, String body) {
        SupportTicket t = staffTicket(principal, ticketId);
        validateBody(body);
        SupportTicketMessage m = SupportTicketMessage.internalNote(t.getId(), principal.userId(), body.trim());
        return MessageDto.of(messageRepository.save(m));
    }

    private SupportTicket staffTicket(AppUserPrincipal principal, Long ticketId) {
        SupportTicket t = ticketRepository.findById(ticketId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Ticket not found"));
        if (!principal.hasRole("SUPER_ADMIN")
                && !principal.hasRole("BUSINESS_OWNER")
                && !principal.hasRole("SUPPORT_STAFF")) {
            List<Long> scope = scopeStoreIds(principal.userId());
            boolean allowed = Objects.equals(t.getAssignedTo(), principal.userId())
                    || (t.getStoreId() != null && scope.contains(t.getStoreId()));
            if (!allowed) {
                throw ApiException.notFound(ErrorCode.NOT_FOUND, "Ticket not found");
            }
        }
        return t;
    }

    private List<Long> scopeStoreIds(Long userId) {
        return storeUserRepository.findByUserId(userId).stream()
                .map(StoreUser::getStoreId).distinct().toList();
    }

    /** OPS-47: customer unread badge — tickets with unread staff replies + total unread messages. */
    @Transactional(readOnly = true)
    public long[] customerUnreadSummary(Long userId) {
        List<Object[]> rows = messageRepository.unreadSummaryForCustomer(userId);
        if (rows.isEmpty()) return new long[]{0, 0};
        Object[] r = rows.get(0);
        return new long[]{((Number) r[0]).longValue(), ((Number) r[1]).longValue()};
    }

    /** OPS-47: staff unread badge over the caller's ticket scope. */
    @Transactional(readOnly = true)
    public long[] staffUnreadSummary(AppUserPrincipal principal) {
        boolean scopeAll = principal.hasRole("SUPER_ADMIN")
                || principal.hasRole("BUSINESS_OWNER")
                || principal.hasRole("SUPPORT_STAFF");
        List<Long> scopeStoreIds = scopeStoreIds(principal.userId());
        if (!scopeAll && scopeStoreIds.isEmpty()) scopeStoreIds = List.of(-1L);
        List<Object[]> rows = messageRepository.unreadSummaryForStaff(
                scopeAll, principal.userId(), scopeStoreIds);
        if (rows.isEmpty()) return new long[]{0, 0};
        Object[] r = rows.get(0);
        return new long[]{((Number) r[0]).longValue(), ((Number) r[1]).longValue()};
    }

    // ---------- shared internals ----------

    private void transition(SupportTicket t, String to, Long actorId, String actorKind, String note) {
        String from = t.getStatus();
        if (from.equals(to)) return;
        t.setStatus(to);
        if ("RESOLVED".equals(to) || "CLOSED".equals(to)) {
            t.setResolvedAt(Instant.now());
        } else {
            t.setResolvedAt(null);
        }
        historyRepository.save(SupportTicketStatusHistory.of(
                t.getId(), from, to, actorId, actorKind, note));
    }

    private void markCustomerRead(Long ticketId) {
        messageRepository.markCustomerRead(ticketId, Instant.now());
    }

    private void markStaffRead(Long ticketId) {
        messageRepository.markStaffRead(ticketId, Instant.now());
    }

    private void checkRateLimit(String bucket) {
        RateLimiter.Result r = rateLimiter.tryAcquire(bucket, MSG_RATE_LIMIT, MSG_RATE_WINDOW_SECONDS);
        if (!r.allowed()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.RATE_LIMITED,
                    "Too many messages — please wait a moment and try again");
        }
    }

    private void validateBody(String body) {
        if (body == null || body.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "body is required");
        }
        if (body.length() > 5000) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "message too long (max 5000 chars)");
        }
    }

    private void validateSubject(String subject) {
        if (subject == null || subject.isBlank() || subject.length() > 200) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "subject is required (max 200 chars)");
        }
    }

    private String normalizeCategory(String category) {
        String cat = category == null ? "" : category.toUpperCase();
        if (!CATEGORIES.contains(cat) && !LEGACY_CATEGORIES.contains(cat)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "category must be one of " + CATEGORIES);
        }
        return cat;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) return null;
        String st = status.toUpperCase();
        if (!STATUSES.contains(st)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown status: " + status);
        }
        return st;
    }

    private void applyAttachment(SupportTicketMessage m, byte[] content,
                                 String originalName, String contentType) {
        if (content == null || content.length == 0) return;
        // store() enforces the 5MB limit and jpeg/png/webp allow-list.
        String url = imageStorage.store(m.getTicketId(), content,
                originalName == null ? "attachment" : originalName, contentType);
        m.setAttachmentUrl(url);
        messageRepository.save(m);
    }

    private void notifyStaffNewTicket(SupportTicket t) {
        String title = "New support ticket " + t.getTicketNumber();
        String body = t.getSubject();
        String data = "{\"ticketId\":" + t.getId() + "}";
        userRepository.findByRoles_CodeIn(STAFF_ROLES).forEach(u ->
                notificationService.notifyUser(u.getId(), "SUPPORT_TICKET", title, body, data));
    }

    private void notifyStaffReply(SupportTicket t, Long customerUserId) {
        String title = "New customer reply on " + t.getTicketNumber();
        String body = t.getSubject();
        String data = "{\"ticketId\":" + t.getId() + "}";
        if (t.getAssignedTo() != null) {
            notificationService.notifyUser(t.getAssignedTo(), "SUPPORT_TICKET", title, body, data);
        } else {
            userRepository.findByRoles_CodeIn(STAFF_ROLES).forEach(u -> {
                if (!u.getId().equals(customerUserId)) {
                    notificationService.notifyUser(u.getId(), "SUPPORT_TICKET", title, body, data);
                }
            });
        }
    }

    private String ticketNumber(Long id) {
        int year = java.time.Year.now().getValue();
        return String.format("TKT-%d-%06d", year, id);
    }

    // ---------- DTOs ----------

    private TicketListItem toListItem(SupportTicket t, Map<Long, Long> unread) {
        SupportTicketMessage last = messageRepository
                .findTopByTicketIdAndKindNotOrderByIdDesc(t.getId(), SupportTicketMessage.KIND_INTERNAL_NOTE)
                .orElse(null);
        String preview = last == null ? null
                : (last.getBody().length() > 120 ? last.getBody().substring(0, 117) + "…" : last.getBody());
        Instant activity = t.getLastMessageAt() != null ? t.getLastMessageAt()
                : (last != null ? last.getCreatedAt() : t.getUpdatedAt());
        return new TicketListItem(t.getId(), t.getTicketNumber(), t.getSubject(), t.getCategory(),
                t.getStatus(), t.getPriority(), t.getOrderId(), t.getStoreId(), t.getAssignedTo(),
                t.getCreatedAt(), t.getUpdatedAt(), activity,
                preview, unread.getOrDefault(t.getId(), 0L));
    }

    private Map<Long, Long> unreadForCustomer(List<SupportTicket> tickets) {
        List<Long> ids = tickets.stream().map(SupportTicket::getId).toList();
        if (ids.isEmpty()) return Map.of();
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : messageRepository.unreadCountsForCustomer(ids)) {
            map.put((Long) row[0], (Long) row[1]);
        }
        return map;
    }

    private Map<Long, Long> unreadForStaff(List<SupportTicket> tickets) {
        List<Long> ids = tickets.stream().map(SupportTicket::getId).toList();
        if (ids.isEmpty()) return Map.of();
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : messageRepository.unreadCountsForStaff(ids)) {
            map.put((Long) row[0], (Long) row[1]);
        }
        return map;
    }

    private TicketDetail detailOf(SupportTicket t, boolean includeInternal) {
        List<SupportTicketMessage> messages = includeInternal
                ? messageRepository.findByTicketIdOrderByCreatedAtAsc(t.getId())
                : messageRepository.findVisibleByTicketId(t.getId());
        List<MessageDto> messageDtos = messages.stream().map(MessageDto::of).toList();
        List<HistoryDto> history = historyRepository.findByTicketIdOrderByIdAsc(t.getId()).stream()
                .map(HistoryDto::of).toList();
        User customer = userRepository.findById(t.getUserId()).orElse(null);
        Order order = t.getOrderId() == null ? null
                : orderRepository.findById(t.getOrderId()).orElse(null);
        Store store = t.getStoreId() == null ? null
                : storeRepository.findById(t.getStoreId()).orElse(null);
        User assignee = t.getAssignedTo() == null ? null
                : userRepository.findById(t.getAssignedTo()).orElse(null);
        return new TicketDetail(
                new TicketListItem(t.getId(), t.getTicketNumber(), t.getSubject(), t.getCategory(),
                        t.getStatus(), t.getPriority(), t.getOrderId(), t.getStoreId(), t.getAssignedTo(),
                        t.getCreatedAt(), t.getUpdatedAt(),
                        t.getLastMessageAt() != null ? t.getLastMessageAt() : t.getUpdatedAt(),
                        null, 0L),
                messageDtos, history,
                customer == null ? null : new CustomerRef(customer.getId(), customer.getFullName(),
                        customer.getPhone(), customer.getEmail()),
                order == null ? null : new OrderRef(order.getId(), order.getOrderNumber()),
                store == null ? null : new StoreRef(store.getId(), store.getName()),
                assignee == null ? null : new StaffRef(assignee.getId(), assignee.getFullName()));
    }

    // ---------- DTO records ----------

    public record TicketListItem(Long id, String ticketNumber, String subject, String category,
                                 String status, String priority, Long orderId, Long storeId,
                                 Long assignedTo, Instant createdAt, Instant updatedAt,
                                 Instant lastActivityAt, String lastMessagePreview, long unreadCount) {}

    public record MessageDto(Long id, Long senderId, boolean staff, String kind, String body,
                             String attachmentUrl, Instant createdAt,
                             Instant customerReadAt, Instant staffReadAt) {
        static MessageDto of(SupportTicketMessage m) {
            return new MessageDto(m.getId(), m.getSenderId(), m.isStaff(), m.getKind(), m.getBody(),
                    m.getAttachmentUrl(), m.getCreatedAt(), m.getCustomerReadAt(), m.getStaffReadAt());
        }
    }

    public record HistoryDto(Long id, String fromStatus, String toStatus, String actorKind,
                             Long actorId, String note, Instant createdAt) {
        static HistoryDto of(SupportTicketStatusHistory h) {
            return new HistoryDto(h.getId(), h.getFromStatus(), h.getToStatus(), h.getActorKind(),
                    h.getActorId(), h.getNote(), h.getCreatedAt());
        }
    }

    public record CustomerRef(Long id, String fullName, String phone, String email) {}
    public record OrderRef(Long id, String orderNumber) {}
    public record StoreRef(Long id, String name) {}
    public record StaffRef(Long id, String fullName) {}

    public record TicketDetail(TicketListItem ticket, List<MessageDto> messages,
                               List<HistoryDto> history, CustomerRef customer,
                               OrderRef order, StoreRef store, StaffRef assignee) {}
}
