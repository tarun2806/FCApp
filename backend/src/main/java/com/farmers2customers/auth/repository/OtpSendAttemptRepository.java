package com.farmers2customers.auth.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.auth.entity.OtpSendAttempt;

public interface OtpSendAttemptRepository extends JpaRepository<OtpSendAttempt, Long> {

    @Query("select count(a) from OtpSendAttempt a where a.createdAt >= :from")
    long countSince(@Param("from") Instant from);

    @Query("select count(a) from OtpSendAttempt a where a.createdAt >= :from and a.success = false")
    long countFailuresSince(@Param("from") Instant from);

    @Query("select a.channel, count(a), sum(case when a.success then 0 else 1 end) "
            + "from OtpSendAttempt a where a.createdAt >= :from group by a.channel")
    List<Object[]> failuresByChannelSince(@Param("from") Instant from);
}
