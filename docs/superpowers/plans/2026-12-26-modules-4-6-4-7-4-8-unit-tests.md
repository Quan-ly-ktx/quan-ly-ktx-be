# Modules 4.6, 4.7, and 4.8 Unit Tests Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add full unit test coverage (Service, Code Generator, Standalone MockMvc Controllers, and ErrorCode) for modules 4.6 (Maintenance Tickets), 4.7 (Violations), and 4.8 (Reports & Dashboard), matching current production code behavior without modifying `src/main/**`.

**Architecture:** All tests run fast and isolated with JUnit 5 + Mockito (`@ExtendWith(MockitoExtension.class)`) and AssertJ; controller tests use `MockMvcBuilders.standaloneSetup` wired with `ResponseFactory`, `AppExceptionHandler`, `PageableHandlerMethodArgumentResolver`, and custom `@AuthenticationPrincipal` resolvers matching existing tests in `src/test/java/com/uit/dormmanagement/controllers/`. Every task verifies via targeted `./mvnw test -Dtest=...`, applies `./mvnw spotless:apply`, and creates one meaningful git commit on branch `test/add-unit-tests`.

**Tech Stack:** Java 25, Spring Boot 4.1.2, JUnit 5, Mockito, AssertJ, Spring MockMvc (standalone), Apache POI (`XSSFWorkbook` for Excel export verification), Spotless (Google Java Format).

**Spec:** `docs/superpowers/specs/2026-12-26-modules-4-6-4-7-4-8-unit-tests-design.md`

## Global Constraints

- Strictly do NOT modify any file under `src/main/**` (including Java sources, resources, and `V1__clean_baseline.sql`).
- Work exclusively on git branch `test/add-unit-tests` using existing git identity (`LeonLH928 <lehuynhanhtuan123@gmail.com>`).
- All unit tests must pass without Docker, PostgreSQL, Redis, or OCI S3.
- All assertions must reflect current production code behavior (do not assert unimplemented SRS rules that would fail).
- Every task must run `./mvnw spotless:apply` and verify targeted `./mvnw test -Dtest=...` passes before committing.
- Stage only the files belonging to the current task (`git add <exact-paths>`, never `git add .`).

## Review Focus

1. **Multipart report image validation & rollback cleanup in `TicketServiceImpl.createTenantTicket`:** zero-byte / >5MB files (`REPORT_IMAGE_SIZE_EXCEEDED`), invalid extension / mismatched declared MIME / Content-Type with charset parameter (`image/png; charset=binary`) / spoofed magic bytes (`UNSUPPORTED_REPORT_IMAGE_FORMAT`), `IOException` reading bytes (`INTERNAL_SERVER_ERROR`), and `TransactionSynchronizationManager` rollback object deletion.
2. **Code generator wrap-around & duplicate retry exhaustion:** `SecureTicketCodeGenerator` and `SecureViolationCodeGenerator` wrapping sequence `9999 -> 0001`, and `TicketServiceImpl`/`ViolationServiceImpl` retrying duplicate codes up to 10 attempts before throwing `IllegalStateException`.
3. **Empty/null/archived boundary cases in `ReportServiceImpl`:** zero beds (`occupancyRate = 0.0`), zero active rooms (`averageRevenuePerRoom = BigDecimal.ZERO`), archived rooms excluded from `getOccupancyReport` & `totalRooms()`, `null` date ranges falling back to default windows, `topViolators` capped at 10, `technicianWorkload` skipping unassigned tickets, and contracts with `endDate` null or outside `[today, today+30]`.
4. **`@JsonAlias("resolutionNote")` & nested `@Valid` parts validation in `TechnicianTicketController`:** both `resolutionNotes` and `resolutionNote` JSON keys bind cleanly; invalid nested `ReplacementPartInput` (blank name, quantity < 1, negative or null unitPrice) returns `400 WEB_400_VAL`.
5. **Controller security metadata & error-envelope boundaries:** `@PreAuthorize` role expressions verified via reflection on all endpoints of all 5 controllers (`MANAGER`, `TECHNICIAN`, `TENANT`), missing required query params (`status` on `PATCH /api/v1/admin/tickets/{id}/status`, `type` on `GET /api/v1/admin/reports/export`) return `400 WEB_400`, and `BaseAppException` maps cleanly through `AppExceptionHandler`.

---

### Task 1: Add `TicketErrorCode` and `ViolationErrorCode` Coverage to `DomainErrorCodeTest`

**Files:**
- Modify: `src/test/java/com/uit/dormmanagement/exceptions/DomainErrorCodeTest.java`

**Interfaces:**
- Consumes: `com.uit.dormmanagement.exceptions.error.TicketErrorCode`, `com.uit.dormmanagement.exceptions.error.ViolationErrorCode`.
- Produces: Two new JUnit tests inside `DomainErrorCodeTest` verifying count, prefixes, non-blank messages, HTTP status codes, and uniqueness of error codes.

- [ ] **Step 1: Add `ticketErrorCode_shouldHaveAllRequiredCodesAndNonBlankFields` and `violationErrorCode_shouldHaveAllRequiredCodesAndNonBlankFields` to `DomainErrorCodeTest.java`**
  - Verify `TicketErrorCode.values()` has size `11`, no duplicate `errorCode`, every entry starts with `TICKET_` with non-blank message and non-null `HttpStatus`, and assert exact code + `HttpStatus` for all 11 constants (`TICKET_NOT_FOUND` 404, `TICKET_CODE_DUPLICATED` 409, `TICKET_INVALID_STATUS_TRANSITION` 409, `TICKET_DEADLINE_PASSED` 400, `INVALID_ASSIGNEE` 400, `REPORTER_NOT_FOUND` 404, `ROOM_NOT_FOUND` 404, `BED_NOT_FOUND` 404, `TENANT_ROOM_ACCESS_DENIED` 403, `REPORT_IMAGE_SIZE_EXCEEDED` 400, `UNSUPPORTED_REPORT_IMAGE_FORMAT` 400).
  - Verify `ViolationErrorCode.values()` has size `6`, no duplicate `errorCode`, every entry starts with `VIOLATION_` with non-blank message and non-null `HttpStatus`, and assert exact code + `HttpStatus` for all 6 constants (`VIOLATION_NOT_FOUND` 404, `VIOLATION_CODE_DUPLICATED` 409, `TENANT_NOT_FOUND` 404, `STAFF_NOT_FOUND` 404, `INVALID_VIOLATION_LEVEL` 400, `VIOLATION_HAS_PAYMENT` 409).

- [ ] **Step 2: Format and run `DomainErrorCodeTest`**
  - Run: `./mvnw spotless:apply && ./mvnw test -Dtest=DomainErrorCodeTest`
  - Expected: `BUILD SUCCESS`, all tests in `DomainErrorCodeTest` pass.

- [ ] **Step 3: Commit Task 1**
  - Run:
    ```bash
    git add src/test/java/com/uit/dormmanagement/exceptions/DomainErrorCodeTest.java
    git commit -m "test(exceptions): add TicketErrorCode and ViolationErrorCode coverage to DomainErrorCodeTest"
    ```

---

### Task 2: Add Unit Tests for `SecureTicketCodeGenerator` and `TicketServiceImpl` (Module 4.6)

**Files:**
- Create: `src/test/java/com/uit/dormmanagement/services/SecureTicketCodeGeneratorTest.java`
- Create: `src/test/java/com/uit/dormmanagement/services/TicketServiceImplTest.java`

**Interfaces:**
- Consumes: `SecureTicketCodeGenerator`, `TicketServiceImpl`, `MaintenanceTicketRepository`, `RoomRepository`, `BedRepository`, `TenantRepository`, `ContractRepository`, `StaffProfileRepository`, `TicketReplacementPartRepository`, `TicketCodeGenerator`, `NotificationService`, `PrivateObjectStorage`.
- Produces: Comprehensive Mockito unit tests covering every public method and branch in `SecureTicketCodeGenerator` and `TicketServiceImpl`.

- [ ] **Step 1: Create `SecureTicketCodeGeneratorTest.java`**
  - Test `generate_formatsWithCurrentDateAndIncrementsSequentially`: verifies `TK-<yyMMdd>-0001` then `TK-<yyMMdd>-0002`.
  - Test `generate_wrapsBackTo0001After9999`: uses `ReflectionTestUtils` to set internal `AtomicInteger sequence` to `9999` and asserts next call produces `TK-<yyMMdd>-0001`.

- [ ] **Step 2: Create `TicketServiceImplTest.java`**
  - Use `@ExtendWith(MockitoExtension.class)` with `@AfterEach` clearing `TransactionSynchronizationManager` if active.
  - Cover all methods and branches:
    1. `getTickets`: trims non-blank search, converts blank/null search to `null`, maps summary fields with and without `assigneeStaff`/`bed`.
    2. `getTicketById`: maps `TicketDetailResponse` (including `updatedAt == createdAt`), throws `TICKET_NOT_FOUND`.
    3. `createTicket`:
       - Happy path without bed/assignee and with valid bed (same room) + active `TECHNICIAN` assignee (verifying current behavior keeps `status = UNASSIGNED`, creates `TICKET_CREATED` notification with dedupe key `TICKET_CREATED_<id>`).
       - Retry when `existsByTicketCode` returns `true` once then `false`; throws `IllegalStateException` when duplicate > 10 attempts.
       - Error paths: `ROOM_NOT_FOUND`, `BED_NOT_FOUND` (missing bed), `BED_NOT_FOUND` (bed belongs to another room), `REPORTER_NOT_FOUND`, `INVALID_ASSIGNEE` (not found/wrong role), `INVALID_ASSIGNEE` (locked technician).
    4. `createTenantTicket`:
       - Error paths: `REPORTER_NOT_FOUND`, no active contract (`TENANT_ROOM_ACCESS_DENIED`), wrong `roomId` (`TENANT_ROOM_ACCESS_DENIED`), wrong `bedId` (`TENANT_ROOM_ACCESS_DENIED`).
       - Happy path without `MultipartFile` (preserves `reportImageFileKey` from request).
       - Happy path with valid JPEG, PNG (including declared MIME with charset `image/png; charset=binary`), and WEBP `MultipartFile` → calls `privateObjectStorage.putObject(...)` with canonical MIME and `tickets/<uuid>.<ext>`.
       - Transaction rollback cleanup: activates `TransactionSynchronizationManager.initSynchronization()`, invokes `createTenantTicket` with valid PNG, triggers `afterCompletion(STATUS_ROLLED_BACK)` → verifies `privateObjectStorage.deleteObject(key)`; also tests `STATUS_COMMITTED` does not delete.
       - Image validation errors: file size > 5MB (`REPORT_IMAGE_SIZE_EXCEEDED`), empty bytes with non-empty trick / size check, invalid/missing extension (`UNSUPPORTED_REPORT_IMAGE_FORMAT`), mismatched declared MIME (`UNSUPPORTED_REPORT_IMAGE_FORMAT`), spoofed magic bytes (`UNSUPPORTED_REPORT_IMAGE_FORMAT`), and `IOException` from `file.getBytes()` (`INTERNAL_SERVER_ERROR`).
    5. `getTenantTickets` & `getTenantTicketById`: happy paths and `REPORTER_NOT_FOUND` / `TICKET_NOT_FOUND`.
    6. `getTechnicianTickets` & `getTechnicianTicketById`: filters by status vs all, resolves active technician, rejects missing staff / non-technician role / locked technician (`INVALID_ASSIGNEE`), rejects unassigned/other-staff ticket (`TICKET_NOT_FOUND`).
    7. `startTechnicianTicket`: happy path `ASSIGNED -> IN_PROGRESS` + `TICKET_STATUS_UPDATED` notification; rejects missing ticket, null or different assignee (`TICKET_NOT_FOUND`), and `COMPLETED` (`TICKET_INVALID_STATUS_TRANSITION`).
    8. `completeTechnicianTicket`: happy path with trimmed `resolutionNotes`, optional `resolutionImageFileKey`, `COMPLETED` + `resolvedAt`, saves `TicketReplacementPart` entries (and skips saving parts when `parts` is null/empty), sends `TICKET_RESOLVED` notification; rejects unassigned/other assignee (`TICKET_NOT_FOUND`) and already `COMPLETED` (`TICKET_INVALID_STATUS_TRANSITION`).
    9. `assignTicket`: happy path from `UNASSIGNED` and re-assign from `ASSIGNED` + `TICKET_STATUS_UPDATED` notification; rejects `IN_PROGRESS` and `COMPLETED` (`TICKET_INVALID_STATUS_TRANSITION`), rejects missing or locked technician (`INVALID_ASSIGNEE`).
    10. `updateTicket`: updates `assigneeStaff` (transitions `UNASSIGNED -> ASSIGNED`, keeps status if already `ASSIGNED`/`IN_PROGRESS`) and `deadlineAt`; rejects missing ticket (`TICKET_NOT_FOUND`) and locked/missing technician (`INVALID_ASSIGNEE`).
    11. `updateTicketStatus`: updates status + notification, sets `resolvedAt` when transitioning to `COMPLETED`, rejects when already `COMPLETED` (`TICKET_INVALID_STATUS_TRANSITION`).
    12. `addResolution`: updates notes/image/deadline, marks `COMPLETED` + sets `resolvedAt` when `resolutionNotes` is non-blank, keeps status when `resolutionNotes` is null/blank, sends `TICKET_RESOLVED` notification, rejects already `COMPLETED`.

- [ ] **Step 3: Format and run Task 2 tests**
  - Run: `./mvnw spotless:apply && ./mvnw test -Dtest=SecureTicketCodeGeneratorTest,TicketServiceImplTest`
  - Expected: `BUILD SUCCESS`, all tests pass.

- [ ] **Step 4: Commit Task 2**
  - Run:
    ```bash
    git add src/test/java/com/uit/dormmanagement/services/SecureTicketCodeGeneratorTest.java \
            src/test/java/com/uit/dormmanagement/services/TicketServiceImplTest.java
    git commit -m "test(ticket): add unit tests for TicketServiceImpl and SecureTicketCodeGenerator"
    ```

---

### Task 3: Add Standalone MockMvc Controller Tests for Module 4.6 (`Admin`, `Technician`, `Tenant` Ticket Controllers)

**Files:**
- Create: `src/test/java/com/uit/dormmanagement/controllers/AdminTicketControllerTest.java`
- Create: `src/test/java/com/uit/dormmanagement/controllers/TechnicianTicketControllerTest.java`
- Create: `src/test/java/com/uit/dormmanagement/controllers/TenantTicketControllerTest.java`

**Interfaces:**
- Consumes: `AdminTicketController`, `TechnicianTicketController`, `TenantTicketController`, `TicketService`, `ResponseFactory`, `AppExceptionHandler`, `UserPrincipal`.
- Produces: Standalone MockMvc unit tests verifying routes, HTTP statuses, envelopes, multipart binding, DTO validation, `@JsonAlias`, exception mapping, and `@PreAuthorize` annotations.

- [ ] **Step 1: Create `AdminTicketControllerTest.java`**
  - Cover all 7 endpoints under `/api/v1/admin/tickets`:
    - `GET /api/v1/admin/tickets` (with filters + pagination → `200`, `PageResponse`).
    - `GET /api/v1/admin/tickets/{id}` (`200`, `404 TICKET_404`).
    - `POST /api/v1/admin/tickets` (`201`, plus invalid body → `400 WEB_400_VAL`).
    - `PATCH /api/v1/admin/tickets/{id}/assign` (`200`, missing `assigneeStaffId` → `400 WEB_400_VAL`, conflict → `409 TICKET_409_STATUS`).
    - `PUT /api/v1/admin/tickets/{id}` (`200`, invalid `resolutionNotes` > 5000 chars → `400 WEB_400_VAL`).
    - `PATCH /api/v1/admin/tickets/{id}/status` (`200`, missing required `status` param → `400 WEB_400`).
    - `PATCH /api/v1/admin/tickets/{id}/resolution` (`200`, conflict → `409 TICKET_409_STATUS`).
  - Reflection test asserting all 7 handler methods carry `@PreAuthorize("hasRole('MANAGER')")`.

- [ ] **Step 2: Create `TechnicianTicketControllerTest.java`**
  - Wire custom `UserPrincipal` argument resolver (`TECHNICIAN`) + `PageableHandlerMethodArgumentResolver` + `AppExceptionHandler`.
  - Cover all 4 endpoints under `/api/v1/technician/tickets`:
    - `GET /api/v1/technician/tickets` (with and without `status` param → `200`, `PageResponse`).
    - `GET /api/v1/technician/tickets/{id}` (`200`, `404 TICKET_404`).
    - `PATCH /api/v1/technician/tickets/{id}/start` (`200`, `409 TICKET_409_STATUS`).
    - `PATCH /api/v1/technician/tickets/{id}/complete`: happy path with `resolutionNotes` + `parts`, happy path with JSON alias `resolutionNote`, validation failures for blank `resolutionNotes` and invalid nested `parts` (blank name / `quantity: 0` / negative `unitPrice` → `400 WEB_400_VAL`).
  - Reflection test asserting all 4 handler methods carry `@PreAuthorize("hasRole('TECHNICIAN')")`.

- [ ] **Step 3: Create `TenantTicketControllerTest.java`**
  - Wire custom `UserPrincipal` argument resolver (`TENANT`) + `PageableHandlerMethodArgumentResolver` + `AppExceptionHandler`.
  - Cover all 3 endpoints under `/api/v1/tenant/tickets`:
    - `POST /api/v1/tenant/tickets` (`multipart/form-data`): happy path with `reportImage` file and without file (`201`), missing required fields (`roomId`/`title`/`description`/`category`/`priority` → `400 WEB_400_VAL`), `403 TICKET_403_ROOM`, `400 TICKET_400_IMAGE_FORMAT`.
    - `GET /api/v1/tenant/tickets` (`200`, `PageResponse`).
    - `GET /api/v1/tenant/tickets/{id}` (`200`, `404 TICKET_404`).
  - Reflection test asserting all 3 handler methods carry `@PreAuthorize("hasRole('TENANT')")`.

- [ ] **Step 4: Format and run Task 3 tests**
  - Run: `./mvnw spotless:apply && ./mvnw test -Dtest=AdminTicketControllerTest,TechnicianTicketControllerTest,TenantTicketControllerTest`
  - Expected: `BUILD SUCCESS`, all tests pass.

- [ ] **Step 5: Commit Task 3**
  - Run:
    ```bash
    git add src/test/java/com/uit/dormmanagement/controllers/AdminTicketControllerTest.java \
            src/test/java/com/uit/dormmanagement/controllers/TechnicianTicketControllerTest.java \
            src/test/java/com/uit/dormmanagement/controllers/TenantTicketControllerTest.java
    git commit -m "test(ticket): add standalone MockMvc unit tests for ticket controllers"
    ```

---

### Task 4: Add Unit Tests for `SecureViolationCodeGenerator` and `ViolationServiceImpl` (Module 4.7)

**Files:**
- Create: `src/test/java/com/uit/dormmanagement/services/SecureViolationCodeGeneratorTest.java`
- Create: `src/test/java/com/uit/dormmanagement/services/ViolationServiceImplTest.java`

**Interfaces:**
- Consumes: `SecureViolationCodeGenerator`, `ViolationServiceImpl`, `ViolationRepository`, `TenantRepository`, `StaffProfileRepository`, `ViolationCodeGenerator`, `NotificationService`.
- Produces: Mockito unit tests covering every public method and branch in `SecureViolationCodeGenerator` and `ViolationServiceImpl`.

- [ ] **Step 1: Create `SecureViolationCodeGeneratorTest.java`**
  - Test `generate_formatsWithCurrentDateAndIncrementsSequentially`: verifies `VP-<yyMMdd>-0001` then `VP-<yyMMdd>-0002`.
  - Test `generate_wrapsBackTo0001After9999`: sets `sequence` to `9999` and asserts next output is `VP-<yyMMdd>-0001`.

- [ ] **Step 2: Create `ViolationServiceImplTest.java`**
  - Cover all methods and branches:
    1. `getViolations`: trims non-blank search, passes `null` for blank/null search, maps `ViolationSummaryResponse`.
    2. `getViolationById`: maps `ViolationDetailResponse` (all tenant/staff/violation fields), throws `VIOLATION_NOT_FOUND`.
    3. `createViolation`:
       - Happy path with `fineAmount == null` → saved with `BigDecimal.ZERO`, notification body does NOT contain `, phạt `.
       - Happy path with `fineAmount > 0` (`level = FINE`) → saved with fine amount, notification `VIOLATION_CREATED` with dedupe key `VIOLATION_CREATED_<id>` and body containing `, phạt <amount> VNĐ`.
       - Retry when `existsByViolationCode` returns `true` then `false`; throws `IllegalStateException` after >10 collisions.
       - Error paths: `TENANT_NOT_FOUND`, `STAFF_NOT_FOUND` (staff missing), `STAFF_NOT_FOUND` (staff user `LOCKED`).
    4. `updateViolation`:
       - Updates all non-null fields (`occurredOn`, `violationType`, `level`, `fineAmount`, `note`).
       - Partial update with null fields preserves existing values.
       - Throws `VIOLATION_NOT_FOUND` when `findByIdForUpdate` returns empty.
    5. `deleteViolation`:
       - Locks via `findByIdForUpdate` and calls `violationRepository.delete(violation)`.
       - Throws `VIOLATION_NOT_FOUND` when not found.

- [ ] **Step 3: Format and run Task 4 tests**
  - Run: `./mvnw spotless:apply && ./mvnw test -Dtest=SecureViolationCodeGeneratorTest,ViolationServiceImplTest`
  - Expected: `BUILD SUCCESS`, all tests pass.

- [ ] **Step 4: Commit Task 4**
  - Run:
    ```bash
    git add src/test/java/com/uit/dormmanagement/services/SecureViolationCodeGeneratorTest.java \
            src/test/java/com/uit/dormmanagement/services/ViolationServiceImplTest.java
    git commit -m "test(violation): add unit tests for ViolationServiceImpl and SecureViolationCodeGenerator"
    ```

---

### Task 5: Add Standalone MockMvc Controller Test for `AdminViolationController` (Module 4.7)

**Files:**
- Create: `src/test/java/com/uit/dormmanagement/controllers/AdminViolationControllerTest.java`

**Interfaces:**
- Consumes: `AdminViolationController`, `ViolationService`, `ResponseFactory`, `AppExceptionHandler`.
- Produces: Standalone MockMvc unit tests for all 5 endpoints and `@PreAuthorize` checks.

- [ ] **Step 1: Create `AdminViolationControllerTest.java`**
  - Cover all 5 endpoints under `/api/v1/admin/violations`:
    - `GET /api/v1/admin/violations` (filters + pagination → `200`, `PageResponse`).
    - `GET /api/v1/admin/violations/{id}` (`200`, `404 VIOLATION_404`).
    - `POST /api/v1/admin/violations` (`201`, invalid payload missing required fields → `400 WEB_400_VAL`, tenant not found → `404 VIOLATION_404_TENANT`).
    - `PUT /api/v1/admin/violations/{id}` (`200`, note > 5000 chars → `400 WEB_400_VAL`, `404 VIOLATION_404`).
    - `DELETE /api/v1/admin/violations/{id}` (`200`, `SuccessResponse` with message `"Xóa vi phạm thành công"`, `404 VIOLATION_404`).
  - Reflection test asserting all 5 handler methods carry `@PreAuthorize("hasRole('MANAGER')")`.

- [ ] **Step 2: Format and run Task 5 tests**
  - Run: `./mvnw spotless:apply && ./mvnw test -Dtest=AdminViolationControllerTest`
  - Expected: `BUILD SUCCESS`, all tests pass.

- [ ] **Step 3: Commit Task 5**
  - Run:
    ```bash
    git add src/test/java/com/uit/dormmanagement/controllers/AdminViolationControllerTest.java
    git commit -m "test(violation): add standalone MockMvc unit tests for AdminViolationController"
    ```

---

### Task 6: Add Unit Tests for `ReportServiceImpl` (Module 4.8)

**Files:**
- Create: `src/test/java/com/uit/dormmanagement/services/ReportServiceImplTest.java`

**Interfaces:**
- Consumes: `ReportServiceImpl`, `RoomRepository`, `BedRepository`, `TenantRepository`, `ContractRepository`, `InvoiceRepository`, `MaintenanceTicketRepository`, `ViolationRepository`, `StaffProfileRepository`, Apache POI `XSSFWorkbook`.
- Produces: Mockito unit tests covering all 6 report methods + `exportReport` for all 6 `ReportType` enum values.

- [ ] **Step 1: Create `ReportServiceImplTest.java`**
  - Cover every method and branch:
    1. `getDashboardStatistics`:
       - Populated dataset: verifies `totalTenants`, `activeTenants`, `totalRooms`, `occupiedRooms` (active rooms), `vacantRooms`, `maintenanceRooms` (`0`), `totalRevenueThisMonth`, `totalOutstandingDebt`, `openTickets` (`UNASSIGNED + ASSIGNED`), `overdueTickets`, `violationsThisMonth`, and rounded `occupancyRate` (e.g., `2/3 = 66.67`).
       - Empty dataset: verifies zero counts, `BigDecimal.ZERO`, and `occupancyRate = 0.0`.
    2. `getOccupancyReport`:
       - Unfiltered (`floor = null`): excludes rooms with `archivedAt != null`, computes overall counts & rate, `byFloor` sorted ascending by floor, and `byRoomType` (`4 giường`, `6 giường`, `8 giường`) sorted by display name with `averagePrice` rounded `HALF_UP`.
       - Floor-filtered (`floor = 2`): delegates to `roomRepository.findByFloor(2)`.
       - Empty rooms: returns zero totals, `overallOccupancyRate = 0.0`, empty lists.
    3. `getRevenueReport`:
       - Explicit `fromMonth`/`toMonth` spanning 3 months (including a gap month with no invoices): verifies `totalRevenue`, `collectedRevenue`, `outstandingDebt` (`status != PAID`), `averageRevenuePerRoom`, 3 `byMonth` items in chronological order, and `byStatus`.
       - Null `fromMonth`/`toMonth`: defaults to 12-month window (`now.minusMonths(11)` .. `now`) and handles zero active rooms (`averageRevenuePerRoom = BigDecimal.ZERO`).
    4. `getViolationReport`:
       - Explicit date range with >10 distinct tenants: verifies `totalViolations`, `totalFineAmount`, `collectedFineAmount = BigDecimal.ZERO`, `byType`, `byLevel`, `byMonth`, and `topViolators` sorted descending by `violationCount` and capped at 10.
       - Null date range: uses default range and empty list returns zeros.
    5. `getTicketReport`:
       - Explicit date range with mixed statuses (`UNASSIGNED`, `ASSIGNED`, `IN_PROGRESS`, `COMPLETED`), overdue & non-overdue deadlines, multiple technicians + unassigned tickets: verifies `totalTickets`, `openTickets`, `inProgressTickets`, `completedTickets`, `overdueTickets`, `averageResolutionTimeHours`, `byCategory`, `byPriority`, `byStatus`, `byMonth`, and `technicianWorkload` (excludes unassigned, sorted descending by `assignedTickets`, calculates `completionRate`).
       - Null date range & empty tickets: `averageResolutionTimeHours = 0.0`, empty breakdowns.
    6. `getTenantReport`:
       - Active & checked-out tenants; active contracts expiring in 3 days, 20 days, 45 days, already expired (`today - 1`), and null `endDate` / null `bed`: verifies `totalTenants`, `activeTenants`, `expiringContracts30Days`, `expiringContracts7Days`, `byStatus`, `byFloor` (sorted by floor with `averageMonthlyRent`), and `upcomingExpiries` (sorted ascending by `contractEndDate`, accurate `daysUntilExpiry`).
    7. `exportReport`:
       - Verifies valid `.xlsx` bytes opened with `XSSFWorkbook` for all 6 `ReportType` values (`DASHBOARD`, `OCCUPANCY`, `REVENUE`, `VIOLATIONS`, `TICKETS`, `TENANTS`), checking exact sheet name, header row cells, and data row values.
       - Verifies runtime error wrapping (`RuntimeException("Failed to export report")`) when an underlying repository throws an exception.

- [ ] **Step 2: Format and run Task 6 tests**
  - Run: `./mvnw spotless:apply && ./mvnw test -Dtest=ReportServiceImplTest`
  - Expected: `BUILD SUCCESS`, all tests pass.

- [ ] **Step 3: Commit Task 6**
  - Run:
    ```bash
    git add src/test/java/com/uit/dormmanagement/services/ReportServiceImplTest.java
    git commit -m "test(report): add unit tests for ReportServiceImpl statistics and Excel export"
    ```

---

### Task 7: Add Standalone MockMvc Controller Test for `AdminReportController` and Run Final Verification (Module 4.8)

**Files:**
- Create: `src/test/java/com/uit/dormmanagement/controllers/AdminReportControllerTest.java`

**Interfaces:**
- Consumes: `AdminReportController`, `ReportService`, `ResponseFactory`, `AppExceptionHandler`.
- Produces: Standalone MockMvc unit tests for all 7 endpoints + final branch-wide verification of all new tests, formatting, and untouched `src/main`.

- [ ] **Step 1: Create `AdminReportControllerTest.java`**
  - Cover all 7 endpoints under `/api/v1/admin/reports`:
    - `GET /api/v1/admin/reports/dashboard` (`200`, verifies key JSON fields).
    - `GET /api/v1/admin/reports/occupancy` (default and with `floor` & `month` params → `200`).
    - `GET /api/v1/admin/reports/revenue` (default and with `fromMonth` & `toMonth` → `200`).
    - `GET /api/v1/admin/reports/violations` (default and with `fromDate` & `toDate` → `200`).
    - `GET /api/v1/admin/reports/tickets` (default and with `fromDate` & `toDate` → `200`).
    - `GET /api/v1/admin/reports/tenants` (`200`).
    - `GET /api/v1/admin/reports/export`: valid `type` (`REVENUE`, `DASHBOARD`) verifies `200`, `Content-Disposition: attachment; filename="<type>-<yyyy-MM-dd>.xlsx"`, `Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`, `Content-Length`, and byte payload; missing `type` param → `400 WEB_400`; invalid `type` enum → `400 WEB_400`.
  - Reflection test asserting all 7 handler methods carry `@PreAuthorize("hasRole('MANAGER')")`.

- [ ] **Step 2: Format and run `AdminReportControllerTest`**
  - Run: `./mvnw spotless:apply && ./mvnw test -Dtest=AdminReportControllerTest`
  - Expected: `BUILD SUCCESS`, all tests pass.

- [ ] **Step 3: Commit Task 7**
  - Run:
    ```bash
    git add src/test/java/com/uit/dormmanagement/controllers/AdminReportControllerTest.java
    git commit -m "test(report): add standalone MockMvc unit tests for AdminReportController"
    ```

- [ ] **Step 4: Run Full Verification Gate across all new/updated tests + Spotless + `src/main` cleanliness**
  - Run:
    ```bash
    ./mvnw spotless:check && \
    ./mvnw test -Dtest="DomainErrorCodeTest,SecureTicketCodeGeneratorTest,TicketServiceImplTest,AdminTicketControllerTest,TechnicianTicketControllerTest,TenantTicketControllerTest,SecureViolationCodeGeneratorTest,ViolationServiceImplTest,AdminViolationControllerTest,ReportServiceImplTest,AdminReportControllerTest" && \
    git diff main --stat && \
    git diff main -- src/main
    ```
  - Expected: `spotless:check` PASS, all 11 test classes PASS with 0 failures/errors/skipped, and `git diff main -- src/main` produces empty output (confirming zero production code changes).
