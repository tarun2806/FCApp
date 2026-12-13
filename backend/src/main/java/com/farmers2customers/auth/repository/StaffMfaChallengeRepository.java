package com.farmers2customers.auth.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.auth.entity.StaffMfaChallenge;

public interface StaffMfaChallengeRepository extends JpaRepository<StaffMfaChallenge, Long> {

    Optional<StaffMfaChallenge> findByTokenHash(String tokenHash);
}
