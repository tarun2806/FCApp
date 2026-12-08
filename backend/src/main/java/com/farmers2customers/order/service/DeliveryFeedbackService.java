package com.farmers2customers.order.service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.auth.service.EmailSender;
import com.farmers2customers.auth.service.TokenService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.order.dto.OrderFeedbackView;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.OrderDeliveryFeedback;
import com.farmers2customers.order.entity.OrderItem;
import com.farmers2customers.order.repository.OrderDeliveryFeedbackRepository;
import com.farmers2customers.order.repository.OrderItemRepository;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;

/**
 * Post-delivery email communication. On order delivery a single email is sent
 * to customers who have a <b>verified</b> email and have not disabled delivery
 * updates — it doubles as the delivery confirmation and carries a secure,
 * expiring, single-use feedback link. One row per order
 * ({@code uk_feedback_order}) guarantees the email is never sent twice, and
 * the row records SENT/FAILED/SKIPPED for delivery tracking.
 */
@Service
public class DeliveryFeedbackService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration LINK_TTL = Duration.ofDays(7);

    private final OrderDeliveryFeedbackRepository feedbackRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository itemRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final EmailSender emailSender;
    private final String customerWebUrl;

    public DeliveryFeedbackService(OrderDeliveryFeedbackRepository feedbackRepository,
                                   OrderRepository orderRepository,
                                   OrderItemRepository itemRepository,
                                   StoreRepository storeRepository,
                                   UserRepository userRepository,
                                   EmailSender emailSender,
                                   @Value("${f2c.web.customer-url:http://localhost:5173}")
                                   String customerWebUrl) {
        this.feedbackRepository = feedbackRepository;
        this.orderRepository = orderRepository;
        this.itemRepository = itemRepository;
        this.storeRepository = storeRepository;
        this.userRepository = userRepository;
        this.emailSender = emailSender;
        this.customerWebUrl = customerWebUrl;
    }

    /**
     * Creates the feedback record for a delivered order and sends the email.
     * Idempotent per order — a second invocation is a no-op.
     */
    @Transactional
    public void handleOrderDelivered(Long orderId) {
        if (feedbackRepository.existsByOrderId(orderId)) {
            return;
        }
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null) {
            return;
        }
        User user = userRepository.findById(order.getUserId()).orElse(null);

        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        OrderDeliveryFeedback feedback = feedbackRepository.save(new OrderDeliveryFeedback(
                orderId, order.getUserId(), TokenService.sha256Hex(rawToken),
                Instant.now().plus(LINK_TTL)));

        boolean eligible = user != null
                && user.getEmail() != null && !user.getEmail().isBlank()
                && user.getEmailVerifiedAt() != null
                && user.isNotifyDeliveryUpdates();
        if (!eligible) {
            feedback.markSkipped();
            feedbackRepository.save(feedback);
            return;
        }

        try {
            String link = customerWebUrl + "/feedback/" + rawToken;
            emailSender.send(EmailSender.Message.of(user.getEmail(),
                    "Order delivered — " + order.getOrderNumber(),
                    "Hi" + (user.getFullName() != null && !user.getFullName().isBlank()
                            ? " " + user.getFullName() : "") + ",\n\n"
                            + "Your order " + order.getOrderNumber() + " has been delivered. "
                            + "We hope everything arrived fresh!\n\n"
                            + "How was your experience? Rate your order and share quick feedback "
                            + "using this secure link (valid for 7 days):\n\n"
                            + link + "\n\n"
                            + "— Farmers2Customers"));
            feedback.markSent();
        } catch (Exception e) {
            feedback.markFailed(e.getMessage());
        }
        feedbackRepository.save(feedback);
    }

    /** Public feedback-page view for a link token. Viewing stays available
     *  after submission (to show the recorded rating); only expiry blocks it. */
    @Transactional(readOnly = true)
    public OrderFeedbackView viewForToken(String rawToken) {
        OrderDeliveryFeedback feedback = findFeedback(rawToken);
        if (feedback.getExpiresAt().isBefore(Instant.now()) && feedback.getUsedAt() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "This feedback link has expired");
        }
        Order order = orderRepository.findById(feedback.getOrderId())
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order not found"));
        List<OrderItem> items = itemRepository.findByOrderId(order.getId());
        String storeName = storeRepository.findById(order.getStoreId())
                .map(Store::getName).orElse(null);
        List<OrderFeedbackView.Item> viewItems = items.stream()
                .map(i -> new OrderFeedbackView.Item(i.getProductName(), i.getVariantName(),
                        i.getQuantity()))
                .toList();
        return new OrderFeedbackView(order.getOrderNumber(), storeName, order.getDeliveredAt(),
                feedback.getExpiresAt(), feedback.getUsedAt() != null,
                feedback.getRating(), feedback.getComment(), viewItems);
    }

    /** Submits rating + optional comment through a valid link token. */
    @Transactional
    public void submitFeedback(String rawToken, int rating, String comment) {
        OrderDeliveryFeedback feedback = usableFeedback(rawToken);
        String trimmed = comment == null || comment.isBlank() ? null : comment.trim();
        feedback.submitFeedback(rating, trimmed);
        feedbackRepository.save(feedback);
    }

    private OrderDeliveryFeedback usableFeedback(String rawToken) {
        OrderDeliveryFeedback feedback = findFeedback(rawToken);
        if (!feedback.isLinkUsable(Instant.now())) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "This feedback link has expired or was already used");
        }
        return feedback;
    }

    private OrderDeliveryFeedback findFeedback(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Feedback link is invalid");
        }
        return feedbackRepository
                .findByTokenHash(TokenService.sha256Hex(rawToken.trim()))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND,
                        "This feedback link is invalid or has expired"));
    }
}
