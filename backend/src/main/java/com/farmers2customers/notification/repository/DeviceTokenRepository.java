package com.farmers2customers.notification.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.notification.entity.DeviceToken;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    Optional<DeviceToken> findByUserIdAndPlatformAndToken(Long userId, String platform, String token);

    Optional<DeviceToken> findByUserIdAndToken(Long userId, String token);

    List<DeviceToken> findByUserIdAndActiveTrue(Long userId);

    /** CRM-44: token health — total / active / failing counts. */
    @org.springframework.data.jpa.repository.Query(
            "select count(d), coalesce(sum(case when d.active then 1 else 0 end), 0), "
                    + "coalesce(sum(case when d.failureCount > 0 then 1 else 0 end), 0) from DeviceToken d")
    List<Object[]> healthCounts();

    void deleteByUserId(Long userId);
}
