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

  List<MaintenanceTicket> findByAssigneeStaffId(UUID assigneeStaffId);

  List<MaintenanceTicket> findByStatus(TicketStatus status);

  List<MaintenanceTicket> findByPriority(TicketPriority priority);

  List<MaintenanceTicket> findByAssigneeStaffIdAndStatus(UUID assigneeStaffId, TicketStatus status);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT t FROM MaintenanceTicket t WHERE t.id = :id")
  Optional<MaintenanceTicket> findByIdForUpdate(@Param("id") UUID id);

  @Query(
      value =
          """
          SELECT t FROM MaintenanceTicket t
          WHERE (:status IS NULL OR t.status = :status)
            AND (:priority IS NULL OR t.priority = :priority)
            AND (:category IS NULL OR t.category = :category)
            AND (:assigneeStaffId IS NULL OR t.assigneeStaff.id = :assigneeStaffId)
            AND (:fromDate IS NULL OR t.createdAt >= :fromDate)
            AND (:toDate IS NULL OR t.createdAt <= :toDate)
            AND (:search IS NULL OR :search = ''
                 OR LOWER(t.ticketCode) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.title) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.description) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.reporterTenant.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.reporterTenant.phone) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.reporterTenant.idCardNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.room.roomNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.assigneeStaff.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.assigneeStaff.user.email) LIKE LOWER(CONCAT('%', :search, '%'))
                 )
          ORDER BY
            CASE t.priority
              WHEN 'URGENT' THEN 0
              WHEN 'HIGH' THEN 1
              WHEN 'NORMAL' THEN 2
            END,
            t.createdAt DESC
          """,
      countQuery =
          """
          SELECT COUNT(t) FROM MaintenanceTicket t
          WHERE (:status IS NULL OR t.status = :status)
            AND (:priority IS NULL OR t.priority = :priority)
            AND (:category IS NULL OR t.category = :category)
            AND (:assigneeStaffId IS NULL OR t.assigneeStaff.id = :assigneeStaffId)
            AND (:fromDate IS NULL OR t.createdAt >= :fromDate)
            AND (:toDate IS NULL OR t.createdAt <= :toDate)
            AND (:search IS NULL OR :search = ''
                 OR LOWER(t.ticketCode) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.title) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.description) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.reporterTenant.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.reporterTenant.phone) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.reporterTenant.idCardNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.room.roomNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.assigneeStaff.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                 OR LOWER(t.assigneeStaff.user.email) LIKE LOWER(CONCAT('%', :search, '%'))
                 )
          """)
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
