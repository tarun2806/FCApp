package com.farmers2customers.user.controller;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.dto.OrderSummaryDto;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.service.OrderService;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.entity.UserStatus;
import com.farmers2customers.user.entity.UserType;
import com.farmers2customers.user.repository.AddressRepository;
import com.farmers2customers.user.repository.UserRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/** Customer directory, profile detail, order history, and account status management. */
@RestController
@RequestMapping("/api/v1/admin/customers")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','SUPPORT_STAFF','OUTLET_MANAGER')")
public class AdminCustomerController {

    public record StatusRequest(@NotBlank String status, String reason) {}

    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final AuditService auditService;

    public AdminCustomerController(UserRepository userRepository, AddressRepository addressRepository,
                                   OrderRepository orderRepository, OrderService orderService,
                                   AuditService auditService) {
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.auditService = auditService;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Page<Map<String, Object>> list(@RequestParam(required = false) String q,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        UserStatus st = null;
        if (status != null && !status.isBlank()) {
            try {
                st = UserStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Invalid customer status");
            }
        }
        String query = q == null || q.isBlank() ? null : q.trim();
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<User> users = userRepository.searchCustomers(UserType.CUSTOMER, st, query, pageable);

        List<Long> ids = users.getContent().stream().map(User::getId).toList();
        Map<Long, Object[]> stats = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Object[] row : orderRepository.customerOrderStats(ids)) {
                stats.put(((Number) row[0]).longValue(), row);
            }
        }

        return users.map(u -> {
            Object[] s = stats.get(u.getId());
            long orderCount = s == null ? 0L : ((Number) s[1]).longValue();
            BigDecimal totalSpent = s == null ? BigDecimal.ZERO : (BigDecimal) s[2];
            Instant lastOrderAt = s == null ? null : (Instant) s[3];
            Map<String, Object> m = new HashMap<>();
            m.put("id", u.getId());
            m.put("fullName", u.getFullName());
            m.put("phone", u.getPhone());
            m.put("email", u.getEmail());
            m.put("status", u.getStatus().name());
            m.put("createdAt", u.getCreatedAt());
            m.put("lastLoginAt", u.getLastLoginAt());
            m.put("orderCount", orderCount);
            m.put("totalSpent", totalSpent);
            m.put("lastOrderAt", lastOrderAt);
            return m;
        });
    }

    @GetMapping("/{userId}")
    @Transactional(readOnly = true)
    public Map<String, Object> detail(@PathVariable Long userId) {
        User u = userRepository.findById(userId)
                .filter(x -> x.getUserType() == UserType.CUSTOMER)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Customer not found"));

        var addresses = addressRepository.findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtDesc(userId);
        var ordersPage = orderRepository.findByUserIdOrderByPlacedAtDesc(userId, PageRequest.of(0, 20));
        List<OrderSummaryDto> orders = orderService.summaries(ordersPage.getContent());

        Map<String, Object> customer = new HashMap<>();
        customer.put("id", u.getId());
        customer.put("fullName", u.getFullName());
        customer.put("phone", u.getPhone());
        customer.put("email", u.getEmail());
        customer.put("emailVerified", u.getEmailVerifiedAt() != null);
        customer.put("status", u.getStatus().name());
        customer.put("marketingConsent", u.isMarketingConsent());
        customer.put("createdAt", u.getCreatedAt());
        customer.put("lastLoginAt", u.getLastLoginAt());

        return Map.of("customer", customer, "addresses", addresses, "recentOrders", orders);
    }

    @PutMapping("/{userId}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER')")
    @Transactional
    public Map<String, Object> updateStatus(@AuthenticationPrincipal AppUserPrincipal principal,
                                            @PathVariable Long userId,
                                            @Valid @RequestBody StatusRequest req) {
        User u = userRepository.findById(userId)
                .filter(x -> x.getUserType() == UserType.CUSTOMER)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Customer not found"));

        UserStatus target;
        try {
            target = UserStatus.valueOf(req.status().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Invalid status");
        }
        if (target == UserStatus.DELETED) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Use account deletion flow for DELETED");
        }
        String before = u.getStatus().name();
        u.setStatus(target);
        userRepository.save(u);

        auditService.recordChange(principal.userId(), "STAFF", "CUSTOMER_STATUS_CHANGED",
                "user", String.valueOf(userId), null, before, target.name(), null);

        return Map.of("id", u.getId(), "status", u.getStatus().name());
    }
}
