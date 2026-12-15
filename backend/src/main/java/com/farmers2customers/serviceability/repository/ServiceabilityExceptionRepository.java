package com.farmers2customers.serviceability.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.serviceability.entity.ServiceabilityException;

public interface ServiceabilityExceptionRepository extends JpaRepository<ServiceabilityException, Long> {

    Optional<ServiceabilityException> findByUserIdAndAddressIdAndStoreIdAndStatus(
            Long userId, Long addressId, Long storeId, String status);

    List<ServiceabilityException> findByStatusOrderByCreatedAtDesc(String status);

    List<ServiceabilityException> findAllByOrderByCreatedAtDesc();
}
