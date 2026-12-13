package com.farmers2customers.user.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.farmers2customers.user.entity.User;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPhone(String phone);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRolesCode(String roleCode);

    /** Staff directory: users holding any of the given role codes. */
    List<User> findByRoles_CodeIn(Collection<String> roleCodes);

    /**
     * Staff &amp; Permissions listing: strictly user_type = 'STAFF'.
     * CUSTOMER accounts (phone-OTP signups) must never appear here — roles
     * alone are not a sufficient filter because customers can hold the
     * CUSTOMER role row.
     */
    @Query("select u from User u where u.userType = :userType")
    org.springframework.data.domain.Page<User> findStaffPage(
            @Param("userType") com.farmers2customers.user.entity.UserType userType,
            org.springframework.data.domain.Pageable pageable);

    long countByUserType(com.farmers2customers.user.entity.UserType userType);

    @Query("select u from User u where u.userType = :userType "
            + "and (:status is null or u.status = :status) "
            + "and (:q is null or lower(coalesce(u.fullName, '')) like lower(concat('%', :q, '%')) "
            + "or lower(coalesce(u.email, '')) like lower(concat('%', :q, '%')) "
            + "or coalesce(u.phone, '') like concat('%', :q, '%')) "
            + "order by u.createdAt desc")
    org.springframework.data.domain.Page<User> searchCustomers(
            @Param("userType") com.farmers2customers.user.entity.UserType userType,
            @Param("status") com.farmers2customers.user.entity.UserStatus status,
            @Param("q") String q,
            org.springframework.data.domain.Pageable pageable);

    @Query("select u from User u left join fetch u.roles where u.id = :id")
    Optional<User> findByIdWithRoles(@Param("id") Long id);

    @Query("select u from User u left join fetch u.roles where u.phone = :phone")
    Optional<User> findByPhoneWithRoles(@Param("phone") String phone);

    @Query("select u from User u left join fetch u.roles where lower(u.email) = lower(:email)")
    Optional<User> findByEmailWithRoles(@Param("email") String email);

    /** Row lock used to serialize per-user address writes (duplicate prevention). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}
