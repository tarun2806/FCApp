package com.farmers2customers.common.audit;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("select a from AuditLog a where (:entityType is null or a.entityType = :entityType) "
            + "and (:entityId is null or a.entityId = :entityId) "
            + "and (:storeId is null or a.storeId = :storeId) "
            + "and (:actorId is null or a.actorId = :actorId) "
            + "order by a.createdAt desc")
    Page<AuditLog> search(@Param("entityType") String entityType,
                          @Param("entityId") String entityId,
                          @Param("storeId") Long storeId,
                          @Param("actorId") Long actorId,
                          Pageable pageable);

    List<AuditLog> findTop200ByOrderByCreatedAtDesc();
}
