package com.uit.dormmanagement.repositories;

import com.uit.dormmanagement.entities.MaintenanceTicket;
import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
import java.time.Instant;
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
public interface MaintenanceTicketRepository extends JpaRepository<MaintenanceTicket, UUID> {
  Optional<MaintenanceTicket> findByTicketCode(String ticketCode);

  boolean existsByTicketCode(String ticketCode);

  List<MaintenanceTicket> findByRoomId(UUID roomId);

  boolean existsByRoomId(UUID roomId);

  boolean existsByBed_IdIn(java.util.Collection<UUID> bedIds);

  List<MaintenanceTicket> findByReporterTenantId(UUID reporterTenantId);

  Page<MaintenanceTicket> findByReporterTenantId(UUID reporterTenantId, Pageable pageable);

  Optional<MaintenanceTicket> findByIdAndReporterTenantId(UUID id, UUID reporterTenantId);

  List<MaintenanceTicket> findByAssigneeStaffId(UUID assigneeStaffId);

  Page<MaintenanceTicket> findByAssigneeStaffId(UUID assigneeStaffId, Pageable pageable);

  Page<MaintenanceTicket> findByAssigneeStaffIdAndStatus(
      UUID assigneeStaffId, TicketStatus status, Pageable pageable);

  Optional<MaintenanceTicket> findByIdAndAssigneeStaffId(UUID id, UUID assigneeStaffId);

  List<MaintenanceTicket> findByStatus(TicketStatus status);

  List<MaintenanceTicket> findByPriority(TicketPriority priority);

  List<MaintenanceTicket> findByAssigneeStaffIdAndStatus(UUID assigneeStaffId, TicketStatus status);

  @Query(
      """
      SELECT DISTINCT mt FROM MaintenanceTicket mt
      LEFT JOIN FETCH mt.room r
      LEFT JOIN FETCH mt.replacementParts rp
      WHERE mt.status = com.uit.dormmanagement.enums.TicketStatus.COMPLETED
        AND mt.resolvedAt >= :startInclusive
        AND mt.resolvedAt < :endExclusive
      ORDER BY mt.resolvedAt DESC, mt.ticketCode ASC
      """)
  List<MaintenanceTicket> findCompletedTicketsBetweenWithParts(
      @Param("startInclusive") Instant startInclusive, @Param("endExclusive") Instant endExclusive);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT t FROM MaintenanceTicket t WHERE t.id = :id")
  Optional<MaintenanceTicket> findByIdForUpdate(@Param("id") UUID id);

  @Query(
      value =
          """
          SELECT t.* FROM maintenance_tickets t
          LEFT JOIN tenants rt ON rt.id = t.reporter_tenant_id
          LEFT JOIN rooms r ON r.id = t.room_id
          LEFT JOIN staff_profiles asg ON asg.id = t.assignee_staff_id
          LEFT JOIN users u ON u.id = asg.user_id
          WHERE (CAST(:status AS varchar) IS NULL OR t.status = :status)
            AND (CAST(:priority AS varchar) IS NULL OR t.priority = :priority)
            AND (CAST(:category AS varchar) IS NULL OR t.category = :category)
            AND (CAST(:assigneeStaffId AS uuid) IS NULL OR t.assignee_staff_id = :assigneeStaffId)
            AND (CAST(:fromDate AS timestamptz) IS NULL OR t.created_at >= :fromDate)
            AND (CAST(:toDate AS timestamptz) IS NULL OR t.created_at <= :toDate)
            AND (CAST(:search AS varchar) IS NULL
                 OR LOWER(t.ticket_code) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.title) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.description) LIKE LOWER('%' || :search || '%')
                 OR LOWER(rt.full_name) LIKE LOWER('%' || :search || '%')
                 OR LOWER(rt.phone) LIKE LOWER('%' || :search || '%')
                 OR LOWER(rt.id_card_number) LIKE LOWER('%' || :search || '%')
                 OR LOWER(r.room_number) LIKE LOWER('%' || :search || '%')
                 OR LOWER(asg.full_name) LIKE LOWER('%' || :search || '%')
                 OR LOWER(u.email) LIKE LOWER('%' || :search || '%')
                 )
          ORDER BY
            CASE t.priority::text
              WHEN 'URGENT' THEN 0
              WHEN 'HIGH' THEN 1
              WHEN 'NORMAL' THEN 2
            END,
            t.created_at DESC
          """,
      countQuery =
          """
          SELECT COUNT(*) FROM maintenance_tickets t
          LEFT JOIN tenants rt ON rt.id = t.reporter_tenant_id
          LEFT JOIN rooms r ON r.id = t.room_id
          LEFT JOIN staff_profiles asg ON asg.id = t.assignee_staff_id
          LEFT JOIN users u ON u.id = asg.user_id
          WHERE (CAST(:status AS varchar) IS NULL OR t.status = :status)
            AND (CAST(:priority AS varchar) IS NULL OR t.priority = :priority)
            AND (CAST(:category AS varchar) IS NULL OR t.category = :category)
            AND (CAST(:assigneeStaffId AS uuid) IS NULL OR t.assignee_staff_id = :assigneeStaffId)
            AND (CAST(:fromDate AS timestamptz) IS NULL OR t.created_at >= :fromDate)
            AND (CAST(:toDate AS timestamptz) IS NULL OR t.created_at <= :toDate)
            AND (CAST(:search AS varchar) IS NULL
                 OR LOWER(t.ticket_code) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.title) LIKE LOWER('%' || :search || '%')
                 OR LOWER(t.description) LIKE LOWER('%' || :search || '%')
                 OR LOWER(rt.full_name) LIKE LOWER('%' || :search || '%')
                 OR LOWER(rt.phone) LIKE LOWER('%' || :search || '%')
                 OR LOWER(rt.id_card_number) LIKE LOWER('%' || :search || '%')
                 OR LOWER(r.room_number) LIKE LOWER('%' || :search || '%')
                 OR LOWER(asg.full_name) LIKE LOWER('%' || :search || '%')
                 OR LOWER(u.email) LIKE LOWER('%' || :search || '%')
                 )
          """,
      nativeQuery = true)
  Page<MaintenanceTicket> findTicketsWithFilters(
      @Param("status") TicketStatus status,
      @Param("priority") TicketPriority priority,
      @Param("category") TicketCategory category,
      @Param("assigneeStaffId") UUID assigneeStaffId,
      @Param("fromDate") Instant fromDate,
      @Param("toDate") Instant toDate,
      @Param("search") String search,
      Pageable pageable);

  long countByStatus(TicketStatus status);

  List<MaintenanceTicket> findByCreatedAtBetween(Instant fromDate, Instant toDate);

  List<MaintenanceTicket> findByDeadlineAtBeforeAndStatusNot(Instant deadline, TicketStatus status);
}
