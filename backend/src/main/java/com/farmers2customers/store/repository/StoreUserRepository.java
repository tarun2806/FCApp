package com.farmers2customers.store.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.entity.StoreUserId;

public interface StoreUserRepository extends JpaRepository<StoreUser, StoreUserId> {

    List<StoreUser> findByUserId(Long userId);

    List<StoreUser> findByStoreId(Long storeId);

    @Query("select su.storeId from StoreUser su where su.userId = :userId")
    List<Long> findStoreIdsByUserId(@Param("userId") Long userId);

    boolean existsByStoreIdAndUserId(Long storeId, Long userId);
}
