package com.farmers2customers.store.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.store.entity.Store;

import jakarta.persistence.LockModeType;

public interface StoreRepository extends JpaRepository<Store, Long> {

    List<Store> findAllByOrderByNameAsc();

    boolean existsByCode(String code);

    /**
     * Pessimistic row lock for checkout's operating-status gate: serializes
     * order placement against a concurrent admin OFFLINE transition so the
     * acceptance check cannot be raced.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Store s where s.id = :id")
    Optional<Store> findWithLockById(@Param("id") Long id);
}
