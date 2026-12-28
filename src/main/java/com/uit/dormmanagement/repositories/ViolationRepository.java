package com.uit.dormmanagement.repositories;

import com.uit.dormmanagement.entities.Violation;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ViolationRepository extends JpaRepository<Violation, UUID> {
  Optional<Violation> findByViolationCode(String violationCode);

  boolean existsByViolationCode(String violationCode);

  List<Violation> findByTenantId(UUID tenantId);

  Page<Violation> findByTenantIdOrderByOccurredOnDescCreatedAtDesc(
      UUID tenantId, Pageable pageable);

  Optional<Violation> findByIdAndTenantId(UUID id, UUID tenantId);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT v FROM Violation v WHERE v.id = :id")
  Optional<Violation> findByIdForUpdate(@Param("id") UUID id);

  @Query(
      value =
          """
          SELECT v.* FROM violations v
          LEFT JOIN tenants t ON t.id = v.tenant_id
          LEFT JOIN staff_profiles ibs ON ibs.id = v.issued_by_staff_id
          LEFT JOIN users u ON u.id = ibs.user_id
          WHERE (CAST(:tenantId AS uuid) IS NULL OR v.tenant_id = :tenantId)
            AND (CAST(:violationType AS varchar) IS NULL OR v.violation_type = :violationType)
            AND (CAST(:level AS varchar) IS NULL OR v.level = :level)
            AND (CAST(:fromDate AS date) IS NULL OR v.occurred_on >= :fromDate)
            AND (CAST(:toDate AS date) IS NULL OR v.occurred_on <= :toDate)
            AND (CAST(:search AS varchar) IS NULL
                 OR LOWER(v.violation_code) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.full_name) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.tenant_code) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.phone) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.id_card_number) LIKE LOWER('%' || :search || '%')
                 OR LOWER(ibs.full_name) LIKE LOWER('%' || :search || '%')
                 OR LOWER(u.email) LIKE LOWER('%' || :search || '%')
                 )
          ORDER BY v.occurred_on DESC, v.created_at DESC
          """,
      countQuery =
          """
          SELECT COUNT(*) FROM violations v
          LEFT JOIN tenants t ON t.id = v.tenant_id
          LEFT JOIN staff_profiles ibs ON ibs.id = v.issued_by_staff_id
          LEFT JOIN users u ON u.id = ibs.user_id
          WHERE (CAST(:tenantId AS uuid) IS NULL OR v.tenant_id = :tenantId)
            AND (CAST(:violationType AS varchar) IS NULL OR v.violation_type = :violationType)
            AND (CAST(:level AS varchar) IS NULL OR v.level = :level)
            AND (CAST(:fromDate AS date) IS NULL OR v.occurred_on >= :fromDate)
            AND (CAST(:toDate AS date) IS NULL OR v.occurred_on <= :toDate)
            AND (CAST(:search AS varchar) IS NULL
                 OR LOWER(v.violation_code) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.full_name) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.tenant_code) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.phone) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.id_card_number) LIKE LOWER('%' || :search || '%')
                 OR LOWER(ibs.full_name) LIKE LOWER('%' || :search || '%')
                 OR LOWER(u.email) LIKE LOWER('%' || :search || '%')
                 )
          """,
      nativeQuery = true)
  Page<Violation> findViolationsWithFilters(
      @Param("tenantId") UUID tenantId,
      @Param("violationType") ViolationType violationType,
      @Param("level") ViolationLevel level,
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate,
      @Param("search") String search,
      Pageable pageable);

  long countByTenantId(UUID tenantId);

  List<Violation> findByOccurredOnBetween(LocalDate fromDate, LocalDate toDate);
}
