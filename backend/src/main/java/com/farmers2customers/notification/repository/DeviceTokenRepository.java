package com.farmers2customers.notification.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.notification.entity.DeviceToken;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    Optional<DeviceToken> findByUserIdAndPlatformAndToken(Long userId, String platform, String token);

    Optional<DeviceToken> findByUserIdAndToken(Long userId, String token);

    List<DeviceToken> findByUserIdAndActiveTrue(Long userId);

    void deleteByUserId(Long userId);
}
