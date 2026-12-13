package com.farmers2customers.auth.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.auth.entity.UserMfaRecoveryCode;

public interface UserMfaRecoveryCodeRepository extends JpaRepository<UserMfaRecoveryCode, Long> {

    List<UserMfaRecoveryCode> findByUserIdAndUsedAtIsNull(Long userId);

    Optional<UserMfaRecoveryCode> findByUserIdAndCodeHashAndUsedAtIsNull(Long userId, String codeHash);

    void deleteByUserId(Long userId);
}
