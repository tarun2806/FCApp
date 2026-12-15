package com.farmers2customers.notification.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.notification.entity.OpsHeartbeat;

public interface OpsHeartbeatRepository extends JpaRepository<OpsHeartbeat, String> {
    Optional<OpsHeartbeat> findByName(String name);
}
