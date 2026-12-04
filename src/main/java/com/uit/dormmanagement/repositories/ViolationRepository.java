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

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT v FROM Violation v WHERE v.id = :id")
  Optional<Violation> findByIdForUpdate(@Param("id") UUID id);

  @Query(
      value =
          """
          SELECT v FROM Violation v
          WHERE (:tenantId IS NULL OR v.tenant.id = :tenantId)
            AND (:violationType IS NULL OR v.violationType = :violationType)
            AND (:level IS NULL OR v.level = :level)
            AND (:fromDate IS NULL OR v.occurredOn >= :fromDate)
            AND (:toDate IS NULL OR v.occurredOn <= :toDate)
            AND (:search IS NULL OR :search = ''
                 OR LOWER(v.violationCode) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.tenant.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.tenant.tenantCode) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.tenant.phone) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.tenant.idCardNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.issuedByStaff.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.issuedByStaff.user.email) LIKE LOWER(CONCAT('%', :search, '%'))
                 )
          ORDER BY v.occurredOn DESC, v.createdAt DESC
          """,
      countQuery =
          """
          SELECT COUNT(v) FROM Violation v
          WHERE (:tenantId IS NULL OR v.tenant.id = :tenantId)
            AND (:violationType IS NULL OR v.violationType = :violationType)
            AND (:level IS NULL OR v.level = :level)
            AND (:fromDate IS NULL OR v.occurredOn >= :fromDate)
            AND (:toDate IS NULL OR v.occurredOn <= :toDate)
            AND (:search IS NULL OR :search = ''
                 OR LOWER(v.violationCode) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.tenant.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.tenant.tenantCode) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.tenant.phone) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.tenant.idCardNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.issuedByStaff.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(v.issuedByStaff.user.email) LIKE LOWER(CONCAT('%', :search, '%'))
                 )
          """)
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
