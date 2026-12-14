package com.farmers2customers.order.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.order.entity.OrderOpsAlert;

public interface OrderOpsAlertRepository extends JpaRepository<OrderOpsAlert, Long> {

    boolean existsByOrderIdAndKind(Long orderId, String kind);

    java.util.List<OrderOpsAlert> findByOrderIdAndKind(Long orderId, String kind);

    List<OrderOpsAlert> findByStoreIdAndKindOrderByCreatedAtDesc(Long storeId, String kind);
}
