package com.uit.dormmanagement.repositories;

import com.uit.dormmanagement.entities.Notification;
import com.uit.dormmanagement.enums.NotificationEventType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {
  List<Notification> findByTenantId(UUID tenantId);

  List<Notification> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

  List<Notification> findByTenantIdAndReadAtIsNull(UUID tenantId);

  @Query(
      value =
          """
          SELECT n FROM Notification n
          WHERE n.tenant.id = :tenantId
            AND (:unreadOnly = FALSE OR n.readAt IS NULL)
            AND (:eventType IS NULL OR n.eventType = :eventType)
          """,
      countQuery =
          """
          SELECT COUNT(n) FROM Notification n
          WHERE n.tenant.id = :tenantId
            AND (:unreadOnly = FALSE OR n.readAt IS NULL)
            AND (:eventType IS NULL OR n.eventType = :eventType)
          """)
  Page<Notification> findByTenantWithFilters(
      @Param("tenantId") UUID tenantId,
      @Param("unreadOnly") boolean unreadOnly,
      @Param("eventType") NotificationEventType eventType,
      Pageable pageable);

  Optional<Notification> findByIdAndTenantId(UUID id, UUID tenantId);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      UPDATE Notification n
      SET n.readAt = :readAt
      WHERE n.tenant.id = :tenantId
        AND n.readAt IS NULL
      """)
  int markAllAsReadForTenant(@Param("tenantId") UUID tenantId, @Param("readAt") Instant readAt);

  long countByTenantIdAndReadAtIsNull(UUID tenantId);

  Optional<Notification> findByDedupeKey(String dedupeKey);

  boolean existsByDedupeKey(String dedupeKey);

  Page<Notification> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

  Page<Notification> findByTenantIdAndReadAtIsNullOrderByCreatedAtDesc(
      UUID tenantId, Pageable pageable);
}
