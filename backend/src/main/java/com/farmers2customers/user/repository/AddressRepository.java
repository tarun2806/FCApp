package com.farmers2customers.user.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.user.entity.Address;

public interface AddressRepository extends JpaRepository<Address, Long> {

    List<Address> findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtDesc(Long userId);

    List<Address> findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtAsc(Long userId);

    Optional<Address> findByIdAndUserIdAndDeletedAtIsNull(Long id, Long userId);

    long countByUserIdAndDeletedAtIsNull(Long userId);

    /** Clears the default flag on all of a user's addresses (single-default invariant). */
    @Modifying
    @Query("update Address a set a.isDefault = false where a.userId = :userId and a.isDefault = true")
    void clearDefault(@Param("userId") Long userId);
}
