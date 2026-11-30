package com.farmers2customers.order.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.order.entity.CouponRedemption;

import jakarta.persistence.LockModeType;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, Long> {
    long countByCouponId(Long couponId);
    long countByCouponIdAndUserId(Long couponId, Long userId);

    /**
     * Locking (current) reads used at checkout: unlike the REPEATABLE READ
     * count queries above, these see the latest committed redemptions after
     * the coupon row lock serializes concurrent checkouts.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r.id from CouponRedemption r where r.couponId = :couponId")
    List<Long> findIdsForUpdateByCouponId(@Param("couponId") Long couponId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r.id from CouponRedemption r where r.couponId = :couponId and r.userId = :userId")
    List<Long> findIdsForUpdateByCouponIdAndUserId(@Param("couponId") Long couponId,
                                                   @Param("userId") Long userId);
}
