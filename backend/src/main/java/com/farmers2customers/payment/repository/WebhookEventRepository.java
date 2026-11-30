package com.farmers2customers.payment.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.payment.entity.WebhookEvent;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, Long> {
    boolean existsByProviderAndProviderEventId(String provider, String providerEventId);
    Optional<WebhookEvent> findByProviderAndProviderEventId(String provider, String providerEventId);
    List<WebhookEvent> findTop50ByProviderAndStatusOrderByReceivedAtAsc(String provider, String status);
}
