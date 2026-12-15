package com.farmers2customers.notification.email;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.farmers2customers.auth.service.EmailSender;
import com.farmers2customers.common.event.CustomerRegisteredEvent;
import com.farmers2customers.common.event.OrderPlacedEvent;
import com.farmers2customers.common.event.SupportReplyEvent;
import com.farmers2customers.support.entity.SupportTicket;
import com.farmers2customers.support.repository.SupportTicketRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;

/**
 * Transactional email notifications. Delivered asynchronously after the
 * originating transaction commits, only to users with a <b>verified</b> email
 * address — unverified or absent emails are skipped (in-app notification
 * remains the fallback channel). Each event is published once by the domain
 * service, so retried requests cannot duplicate sends.
 */
@Component
public class TransactionalEmailListener {

    private static final Logger log = LoggerFactory.getLogger(TransactionalEmailListener.class);
    private static final Locale IN = Locale.forLanguageTag("en-IN");

    private final EmailSender emailSender;
    private final UserRepository userRepository;
    private final SupportTicketRepository ticketRepository;
    private final com.farmers2customers.notification.service.NotificationService notificationService;
    private final com.farmers2customers.notification.repository.CrmTouchRepository crmTouchRepository;

    public TransactionalEmailListener(EmailSender emailSender, UserRepository userRepository,
                                      SupportTicketRepository ticketRepository,
                                      com.farmers2customers.notification.service.NotificationService notificationService,
                                      com.farmers2customers.notification.repository.CrmTouchRepository crmTouchRepository) {
        this.emailSender = emailSender;
        this.userRepository = userRepository;
        this.ticketRepository = ticketRepository;
        this.notificationService = notificationService;
        this.crmTouchRepository = crmTouchRepository;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderPlaced(OrderPlacedEvent event) {
        handleOrderPlaced(event);
    }

    /** Synchronous body — also invoked by the transactional-outbox consumer. */
    public void handleOrderPlaced(OrderPlacedEvent event) {
        verifiedEmail(event.userId()).ifPresent(to -> {
            String total = NumberFormat.getCurrencyInstance(IN).format(event.total());
            emailSender.send(EmailSender.Message.of(to,
                    "Order confirmed — " + event.orderNumber(),
                    "Hi,\n\nYour order " + event.orderNumber() + " has been placed successfully. "
                            + "Total: " + total + " " + event.currency() + ".\n\n"
                            + "You can track its status in the Farmers2Customers app or website.\n\n"
                            + "— Farmers2Customers"));
            log.info("Order confirmation email sent for {}", event.orderNumber());
        });
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCustomerRegistered(CustomerRegisteredEvent event) {
        handleCustomerRegistered(event);
    }

    /** Synchronous body — also invoked by the transactional-outbox consumer. */
    public void handleCustomerRegistered(CustomerRegisteredEvent event) {
        sendWelcomeOnce(event.userId());
        verifiedEmail(event.userId()).ifPresent(to ->
                emailSender.send(EmailSender.Message.of(to,
                        "Welcome to Farmers2Customers",
                        "Hi,\n\nYour Farmers2Customers account is ready. "
                                + "You can now shop fresh groceries from local farms.\n\n"
                                + "— Farmers2Customers")));
    }

    /**
     * CRM-39: durable in-app/push welcome, exactly-once per user via the
     * crm_touches dedupe key — safe under both the legacy event path and a
     * future at-least-once outbox redelivery.
     */
    private void sendWelcomeOnce(Long userId) {
        if (userId == null) return;
        try {
            String dedupeKey = "welcome-" + userId;
            if (crmTouchRepository.findByDedupeKey(dedupeKey).isPresent()) {
                return;
            }
            crmTouchRepository.saveAndFlush(com.farmers2customers.notification.entity.CrmTouch.of(
                    com.farmers2customers.notification.entity.CrmTouch.KIND_WELCOME,
                    dedupeKey, userId, null, null, "registration welcome"));
            notificationService.notifyUser(userId, "WELCOME",
                    "Welcome to Farmers2Customers",
                    "Your account is ready — shop fresh groceries from local farms.",
                    null);
        } catch (Exception e) {
            log.warn("Welcome notification failed for user {}: {}", userId, e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSupportReply(SupportReplyEvent event) {
        handleSupportReply(event);
    }

    /** Synchronous body — also invoked by the transactional-outbox consumer. */
    public void handleSupportReply(SupportReplyEvent event) {
        Optional<User> user = verifiedEmailUser(event.customerUserId());
        Optional<SupportTicket> ticket = ticketRepository.findById(event.ticketId());
        if (user.isEmpty() || ticket.isEmpty()) return;
        emailSender.send(EmailSender.Message.replyTo(user.get().getEmail(),
                "Re: " + ticket.get().getSubject(),
                "Hi,\n\nOur support team replied to your ticket \""
                        + ticket.get().getSubject() + "\". "
                        + "Open the app or website to read the full response.\n\n"
                        + "— Farmers2Customers Support",
                "support@farmers2customers.com"));
    }

    /** Verified-email users only — never send to unverified addresses. */
    private Optional<String> verifiedEmail(Long userId) {
        return verifiedEmailUser(userId).map(User::getEmail);
    }

    private Optional<User> verifiedEmailUser(Long userId) {
        if (userId == null) return Optional.empty();
        return userRepository.findByIdWithRoles(userId)
                .filter(u -> u.getEmail() != null && !u.getEmail().isBlank()
                        && u.getEmailVerifiedAt() != null);
    }
}
