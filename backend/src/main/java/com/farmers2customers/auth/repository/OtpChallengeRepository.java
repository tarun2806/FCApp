package com.farmers2customers.auth.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.auth.entity.OtpChallenge;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, Long> {

    Optional<OtpChallenge> findTopByIdentifierAndChannelAndPurposeAndConsumedAtIsNullOrderByIdDesc(
            String identifier, String channel, String purpose);

    long countByIdentifierAndChannelAndPurposeAndCreatedAtAfter(
            String identifier, String channel, String purpose, Instant since);

    @Modifying
    @Query("update OtpChallenge o set o.consumedAt = :now "
            + "where o.identifier = :identifier and o.channel = :channel "
            + "and o.purpose = :purpose and o.consumedAt is null")
    int invalidateOpenChallenges(@Param("identifier") String identifier,
                                 @Param("channel") String channel,
                                 @Param("purpose") String purpose,
                                 @Param("now") Instant now);

    List<OtpChallenge> findByExpiresAtBefore(Instant cutoff);
}
