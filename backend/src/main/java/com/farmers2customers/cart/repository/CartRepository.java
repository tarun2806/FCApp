package com.farmers2customers.cart.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.cart.entity.Cart;

public interface CartRepository extends JpaRepository<Cart, Long> {

    Optional<Cart> findByUserId(Long userId);

    Optional<Cart> findByGuestToken(String guestToken);

    /** Re-points carts referencing an address (e.g. after dedupe/delete). */
    @Modifying
    @Query("update Cart c set c.addressId = :toId where c.addressId = :fromId")
    int reassignAddress(@Param("fromId") Long fromId, @Param("toId") Long toId);

    long countByAddressId(Long addressId);
}
