# KTX Hub Backend — Phase 5 (Module 4.10 Tenant Portal) API Contract Inventory & Verification Report

- **Authoritative Baseline:** SRS v3.4.1 FINAL | Logical ERD v3.6 FINAL | Conceptual ERD v3.5 FINAL
- **Repository Branch:** `feat/orca-phase5-tenant-portal` (branched from `origin/vibecode` @ `f2460e0`, PR `#6`)
- **Frontend Prototype Reference (Read-only):** `/home/chinh/Projects/dorm-management-prototype` (`feature/backend-api-integration` @ `d87a76d`)
- **Execution Date:** December 20, 2026
- **Stack:** Java 25 | Spring Boot `4.1.2` | PostgreSQL 16/17 + Flyway (`V1__clean_baseline.sql`) | Redis 8 | AWS SDK for Java v2 (`software.amazon.awssdk:s3` BOM `2.59.10`) | Apache POI `5.4.0` (`poi-ooxml`) | OpenPDF `2.0.3` + `NotoSans-Regular.ttf` | OpenAPI `/v3/api-docs` & Scalar `/scalar` (`/docs`)
- **Implementation Mode:** Phase 5 Module 4.10 Tenant Portal (`FR-25`, `FR-26` reuse, `FR-27`; Tasks `5-1`..`5-4`; zero `src/main/**`, `V1__clean_baseline.sql`, JPA entity, or `pom.xml` changes in `5-4`; Module `4.6` Maintenance & Module `4.7` Violations intentionally NOT implemented here and documented under §4; Phase 2 deferred findings `F-01`, `F-04`, `F-06`, `F-07` untouched)
- **Verification Status (Task `5-4`):**
  - **Compilation:** `./mvnw -DskipTests compile` → `BUILD SUCCESS` (`274` main Java source files)
  - **Scoped Spotless Check:** `./mvnw spotless:check` on Task `5-4` Java files (`OpenApiContractVerificationTest`, `TenantPortalE2ETest`) → `BUILD SUCCESS`
  - **Full Offline Suite:** `./mvnw test` → **`662`** offline tests passed (`Tests run: 664, Failures: 0, Errors: 0, Skipped: 2` opt-in live smoke tests `OciS3LiveSmokeTest` and `VietQrLiveConfigSmokeTest`)
  - **Live OCI S3 Smoke Test:** `OCI_SMOKE_TEST_ENABLED=true ./mvnw test -Dtest=OciS3LiveSmokeTest` → **`1 / 1`** passed (`Failures: 0, Errors: 0, Skipped: 0`)
  - **Live VietQR Config Smoke Test:** `VIETQR_SMOKE_TEST_ENABLED=true ./mvnw test -Dtest=VietQrLiveConfigSmokeTest` → **`1 / 1`** passed (`Failures: 0, Errors: 0, Skipped: 0`; ZERO secrets logged or printed; Real Banking App Scan previously **VERIFIED** by owner on Phase 4)
  - **Live `curl` Verification Script:** [phase-5-tenant-portal-verification.sh](curl/phase-5-tenant-portal-verification.sh) → **`SCRIPTED & READY`** (`bash -n docs/audits/curl/phase-5-tenant-portal-verification.sh` passed; ready to execute against a live running server with Tenant credentials)

---

## 1. Executive Summary & Sequential Delivery Ledger

Phase 5 delivers **Module 4.10 — Tenant Portal (`FR-25` Electronic Room Card & Privacy-Filtered Roommate List, `FR-26` Reuse of Existing Tenant Invoice & VietQR APIs, and `FR-27` System-Generated Tenant Notifications & Daily Due/Overdue Reminder Scheduler)** across `TenantPortalController` (`1` endpoint) and `TenantNotificationController` (`4` endpoints), without duplicating any existing Phase 2/3/4 Tenant endpoints and without introducing any Admin notification compose or broadcast routes (`FR-27 §2`).

### Sequential Delivery Ledger on `feat/orca-phase5-tenant-portal`

| Step | Commit | Scope Delivered | Verification Status |
|---|---|---|---|
| **Baseline (`vibecode`)** | `f2460e0` | PR `#6` (`feat/orca-phase2-to-fr14` → `vibecode`): Phase 2 Hardening, Phase 3A OCI S3, Phase 3B Onboarding/Contracts, Phase 4 Billing/VietQR, Module 4.4 FR-14 | Merged baseline (`626` offline + `2` live smoke tests) |
| **Task `5-1`** | `cee046a` | `NotificationErrorCode` (`NOTIFICATION_404`), `DataIntegrityViolationClassifier` (`uq_notifications_dedupe_key`), `NotificationRepository` (filters + bulk `@Modifying` `markAllAsReadForTenant`), `NotificationService`/`Impl` (all 9 `NotificationEventType`s + sort whitelist + idempotent `markAsRead` + `notifyViolationCreated` hook), `InvoiceReminderService`/`Impl` (`REQUIRES_NEW` per-invoice isolation) + `InvoiceReminderScheduler` (`0 0 8 * * *`, `Asia/Ho_Chi_Minh`), automatic event hooks wired into `InvoiceIssuanceServiceImpl`, `InvoiceServiceImpl`, `VehicleServiceImpl`, `VehicleChangeRequestServiceImpl` | QA **APPROVED** (`0` findings; `639` offline + `2` live smoke tests) |
| **Task `5-2`** | `82c5909` | `FR-25` DTOs (`RoommateSummaryResponse`, `TenantActiveRoomResponse`, `TenantDebtSummaryResponse`, `TenantRoomCardResponse`), `ContractRepository.findActiveRoommateContracts`, `TenantPortalService`/`Impl` (renewal effective end date, `remainingDays >= 0`, `occupiedBeds`, strict `{ fullName, bedCode }` roommate whitelist, `CHECKED_OUT` `currentRoom = null` zero-leakage, personal `debtSummary` & `unreadNotificationCount`) | QA **APPROVED** (`0` findings; `648` offline tests) |
| **Task `5-3`** | `23220aa` | `TenantPortalController` (`GET /api/v1/tenant/portal/room-card`) + `TenantNotificationController` (`GET`, `GET /unread-count`, `PATCH /{id}/read`, `PATCH /read-all`), `TenantPortalControllerTest`, `TenantNotificationControllerTest`, `TenantPortalSecurityIntegrationTest` | QA **APPROVED** (`0` findings; `661` offline tests) |
| **Task `5-4`** | *Granular commits* | Expanded `OpenApiContractVerificationTest` (all 5 Phase 5 endpoints + absence of `/api/v1/admin/notification*` compose/broadcast routes + all 9 streaming endpoints verified), `TenantPortalE2ETest`, executable `docs/audits/curl/phase-5-tenant-portal-verification.sh`, Phase 5 audit inventory, and Phase 2 header sync | **`662`** offline (`664` total incl. 2 skipped) + **`1 / 1`** OCI smoke + **`1 / 1`** VietQR smoke + `bash -n` PASS |

### Key Phase 5 Architectural Invariants

1. **Zero Schema, Entity & Dependency Mutations:** `V1__clean_baseline.sql` (20 PostgreSQL tables, including `notifications`, `uq_notifications_dedupe_key`, `contracts`, `contract_renewals`, `invoices`, `vehicles`, `vehicle_change_requests`), all JPA entities, and `pom.xml` remain completely untouched; `ddl-auto: validate` passes on real PostgreSQL 16 Testcontainers.
2. **Strict `FR-25 §2` Roommate Privacy Whitelist:** `RoommateSummaryResponse` contains **strictly** two components: `fullName` and `bedCode` (not even roommate `UUID`, CCCD, phone, email, address, contract, or debt). Enforced at the Backend DTO/service layer and verified both via reflection (`TenantPortalE2ETest`) and live HTTP JSON key inspection (`TenantPortalSecurityIntegrationTest` & `phase-5-tenant-portal-verification.sh`).
3. **Strict `FR-25 §3` & `FR-27 §4` `CHECKED_OUT` Semantics:**
   - Checked-out tenants calling `GET /api/v1/tenant/portal/room-card` receive `residentStatus = CHECKED_OUT`, `hasActiveResidency = false`, `currentRoom = null` (zero leakage of former room or former roommates), descriptive `statusMessage`, `hasHistoryAccess = true`, plus their own `debtSummary` and `unreadNotificationCount`.
   - Checked-out tenants retain access to historical contracts, invoices, vehicles, and notifications, and continue receiving unsettled rent notifications (`INVOICE_DUE`, `INVOICE_OVERDUE`, `PAYMENT_PROOF_REJECTED`, `PAYMENT_CONFIRMED`).
4. **System-Only `FR-27 §2` Notifications & Deterministic Deduplication:**
   - Zero Manager/Admin notification compose or broadcast API exists (verified in `OpenApiContractVerificationTest`).
   - Inline event hooks (`INVOICE_ISSUED`, `PAYMENT_CONFIRMED`, `PAYMENT_PROOF_REJECTED`, `VEHICLE_REGISTRATION_REJECTED`, `VEHICLE_CHANGE_APPROVED`, `VEHICLE_CHANGE_REJECTED`, and `VIOLATION_CREATED`) run inside the caller's transaction so rolled-back mutations never emit phantom notifications.
   - `InvoiceReminderService` queries candidate `DEBT` invoice IDs in an outer read-only transaction and executes each reminder in an isolated `PROPAGATION_REQUIRES_NEW` sub-transaction, catching `uq_notifications_dedupe_key` conflicts outside the sub-transaction to prevent PostgreSQL `SQLSTATE 25P02` aborts.
   - `InvoiceReminderScheduler` runs daily at `0 0 8 * * *` (`Asia/Ho_Chi_Minh`) and is gated by `app.scheduler.enabled`.
5. **Cross-Tenant Isolation & Sort Hygiene:**
   - `GET /api/v1/tenant/notifications`, `GET /unread-count`, `PATCH /{id}/read`, and `PATCH /read-all` are strictly bound to `@AuthenticationPrincipal UserPrincipal`.
   - Marking a non-existent or another tenant's notification returns `404 NOTIFICATION_404` without leaking existence.
   - `PATCH /{id}/read` is idempotent and preserves the original `readAt` timestamp on repeated calls.
   - `GET /api/v1/tenant/notifications` sanitizes `?sort` against an explicit whitelist (`createdAt`, `eventType`, `readAt`, falling back to `createdAt DESC`) so unknown sort fields never trigger `500 PropertyReferenceException`.

---

## 2. Complete Phase 5 API Contract Inventory

### 2.1. New Phase 5 Endpoints (5 `TENANT`-Only Endpoints)

All 5 routes require `@PreAuthorize("hasRole('TENANT')")` (anonymous → `401 WEB_401`, `MANAGER`/`TECHNICIAN` → `403 WEB_403`) and support both `ACTIVE` and `CHECKED_OUT` tenants. All responses use standard `ResponseFactory` envelopes.

| # | HTTP Method | Route | Request / Query / Path Params | Success Status & Envelope Payload | Error Codes |
|---|---|---|---|---|---|
| 1 | `GET` | `/api/v1/tenant/portal/room-card` | Bearer JWT (`TENANT`) | `200 OK` → `SingleResponse<TenantRoomCardResponse>` (`tenantId`, `tenantCode`, `fullName`, `residentStatus`, `hasActiveResidency`, `statusMessage`, `hasHistoryAccess`, `currentRoom` [`TenantActiveRoomResponse` with `roomId`, `roomNumber`, `floor`, `genderPolicy`, `totalBeds`, `occupiedBeds`, `bedId`, `bedCode`, `contractId`, `contractCode`, `startDate`, `effectiveEndDate`, `remainingDays`, `effectiveMonthlyRent`, `roommates: [{ fullName, bedCode }]`, or `null` when `CHECKED_OUT`], `debtSummary` [`TenantDebtSummaryResponse`], `unreadNotificationCount`) | `TENANT_404` (404)<br>`WEB_401` (401)<br>`WEB_403` (403) |
| 2 | `GET` | `/api/v1/tenant/notifications` | Query:<br>• `unreadOnly` (optional `boolean`, default `false`)<br>• `eventType` (optional `NotificationEventType`)<br>• `Pageable` (default `size=20`, sort `createdAt DESC`; sanitized whitelist: `createdAt`, `eventType`, `readAt`) | `200 OK` → `SingleResponse<PageResponse<TenantNotificationResponse>>` (`id`, `eventType`, `title`, `body`, `read`, `readAt`, `createdAt`) | `TENANT_404` (404)<br>`WEB_400_VAL` (400)<br>`WEB_401` (401)<br>`WEB_403` (403) |
| 3 | `GET` | `/api/v1/tenant/notifications/unread-count` | Bearer JWT (`TENANT`) | `200 OK` → `SingleResponse<UnreadNotificationCountResponse>` (`{ unreadCount }`) | `TENANT_404` (404)<br>`WEB_401` (401)<br>`WEB_403` (403) |
| 4 | `PATCH` | `/api/v1/tenant/notifications/{id}/read` | Path: `id` (`UUID`) | `200 OK` → `SingleResponse<TenantNotificationResponse>` *(idempotent: preserves existing `readAt`)* | `NOTIFICATION_404` (404 — missing or another tenant's)<br>`TENANT_404` (404)<br>`WEB_400_VAL` (400)<br>`WEB_401` (401)<br>`WEB_403` (403) |
| 5 | `PATCH` | `/api/v1/tenant/notifications/read-all` | Bearer JWT (`TENANT`) | `200 OK` → `SingleResponse<MarkAllNotificationsReadResponse>` (`{ updatedCount }`) | `TENANT_404` (404)<br>`WEB_401` (401)<br>`WEB_403` (403) |

### 2.2. Reused Existing Tenant Portal Endpoints (Zero Duplication)

Phase 5 reuses all existing Phase 2, Phase 3B, and Phase 4 Tenant APIs without creating duplicate wrapper routes:

| Portal Surface | Reused Endpoints | Source Phase |
|---|---|---|
| **Auth & Account** | `GET /api/v1/users/me`, `PATCH /api/v1/tenant/profile`, `POST /api/v1/auth/change-password`, `POST /api/v1/auth/logout`, `POST /api/v1/auth/logout-all` | Phase 2 |
| **Contracts & Documents (`FR-25`)** | `GET /api/v1/tenant/contracts/me`, `GET /api/v1/tenant/contracts`, `GET /api/v1/tenant/contracts/{id}`, `GET/HEAD /api/v1/tenant/contracts/{contractId}/documents/{documentId}/content` | Phase 3B |
| **Invoices, VietQR & Payment Proof (`FR-26`)** | `GET /api/v1/tenant/invoices`, `GET /api/v1/tenant/invoices/{id}`, `POST /api/v1/tenant/invoices/{id}/proof`, `GET/HEAD /api/v1/tenant/invoices/{id}/proof/content` | Phase 4 |
| **Vehicles & Change Requests (`FR-08`)** | `GET /api/v1/tenant/vehicles/me`, `GET /api/v1/tenant/vehicles`, `POST /api/v1/tenant/vehicles`, `GET/HEAD /api/v1/tenant/vehicles/{vehicleId}/evidence/{side}`, `GET/POST /api/v1/tenant/vehicle-change-requests`, `GET /api/v1/tenant/vehicle-change-requests/{id}`, `GET/HEAD /api/v1/tenant/vehicle-change-requests/{requestId}/evidence/{side}` | Phase 2 *(Phase 5 wires FR-27 notifications)* |

---

## 3. Domain Error Code, Constraint Mapping & `NotificationEventType` Coverage Matrix

### 3.1. `NotificationErrorCode` & PostgreSQL Constraint Mapping

| Item | Constant / Index | `errorCode` / Target | HTTP Status | Message / Trigger |
|---|---|---|---|---|
| **Error Code** | `NotificationErrorCode.NOTIFICATION_NOT_FOUND` | `NOTIFICATION_404` | `404 NOT_FOUND` | `"Không tìm thấy thông báo tương ứng"` — missing notification ID or owned by a different tenant |
| **Unique Index** | `uq_notifications_dedupe_key` (`V1__clean_baseline.sql`) | `DataIntegrityViolationClassifier.matchesUniqueConstraint(ex, "uq_notifications_dedupe_key")` | Handled internally (idempotent dedupe skip in `InvoiceReminderServiceImpl`) | Prevents duplicate notification delivery under concurrent scheduler/event runs |

### 3.2. Complete 9-Entry `NotificationEventType` Matrix

| # | `NotificationEventType` | Trigger Source | Deterministic `dedupe_key` | Phase 5 Status |
|---|---|---|---|---|
| 1 | `INVOICE_ISSUED` | `InvoiceIssuanceServiceImpl.issueMonthlyInvoiceIfAbsent` (Onboarding `T03`, Renewal catch-up `T05`, Monthly Batch) | `"INVOICE_ISSUED:" + invoice.getId()` | **WIRED & VERIFIED** |
| 2 | `INVOICE_DUE` | `InvoiceReminderServiceImpl` / `InvoiceReminderScheduler` (`status = DEBT && dueOn == today`, `ACTIVE` & `CHECKED_OUT`) | `"INVOICE_DUE:" + invoice.getId() + ":" + invoice.getDueOn()` | **WIRED & VERIFIED** |
| 3 | `INVOICE_OVERDUE` | `InvoiceReminderServiceImpl` / `InvoiceReminderScheduler` (`status = DEBT && dueOn < today`, `ACTIVE` & `CHECKED_OUT`) | `"INVOICE_OVERDUE:" + invoice.getId()` | **WIRED & VERIFIED** |
| 4 | `PAYMENT_CONFIRMED` | `InvoiceServiceImpl.confirmCashPayment` & `confirmTransferPayment` (`ACTIVE` & `CHECKED_OUT`) | `"PAYMENT_CONFIRMED:" + invoice.getId()` | **WIRED & VERIFIED** |
| 5 | `PAYMENT_PROOF_REJECTED` | `InvoiceServiceImpl.rejectProof` (`ACTIVE` & `CHECKED_OUT`; captures `proofSubmittedAt` before clearing) | `"PAYMENT_PROOF_REJECTED:" + invoice.getId() + ":" + rejectedProofSubmittedAt.toEpochMilli()` | **WIRED & VERIFIED** |
| 6 | `VEHICLE_REGISTRATION_REJECTED` | `VehicleServiceImpl.rejectVehicle` (includes rejection reason) | `"VEHICLE_REGISTRATION_REJECTED:" + vehicle.getId()` | **WIRED & VERIFIED** |
| 7 | `VEHICLE_CHANGE_APPROVED` | `VehicleChangeRequestServiceImpl.approve` (notes preserved card code) | `"VEHICLE_CHANGE_APPROVED:" + request.getId()` | **WIRED & VERIFIED** |
| 8 | `VEHICLE_CHANGE_REJECTED` | `VehicleChangeRequestServiceImpl.reject` (includes rejection reason) | `"VEHICLE_CHANGE_REJECTED:" + request.getId()` | **WIRED & VERIFIED** |
| 9 | `VIOLATION_CREATED` | Teammate Module 4.7 (`FR-19`) | `"VIOLATION_CREATED:" + violationId` | **PUBLIC HOOK EXPOSED & TESTED (`NotificationService.notifyViolationCreated(...)`); Module 4.7 integration gap documented in §4** |

---

## 4. Module 4.6 / 4.7 Integration Gaps & `origin/main` Branch Coordination Notes

Phase 5 intentionally **does NOT implement** Module 4.6 (Maintenance) or Module 4.7 (Violations) on `vibecode`. However, a live check of `origin/main` (at `41adf1a`) confirmed that teammates have already merged PRs `#7`–`#11` directly into `origin/main` while `vibecode` (`f2460e0`, PR `#6`) has not yet been integrated with `main`:

1. **Module 4.6 — Maintenance / Incident Reporting (`FR-17`, `FR-18`, Tab 4 `Báo hỏng`):**
   - *On `vibecode`:* Entities `MaintenanceTicket` & `TicketReplacementPart` + repositories exist from Phase 1; controllers are not implemented on `vibecode`.
   - *On `origin/main` (teammate PRs `#8`, `#9`, `#10`):* Teammates added `AdminTicketController`, `TenantTicketController`, and `TechnicianTicketController`.
   - *Proposed / Alignment Contract for Final Integration:* Ensure `GET /api/v1/tenant/tickets`, `GET /api/v1/tenant/tickets/{id}`, `POST /api/v1/tenant/tickets` (`ACTIVE` only), and authorized OCI S3 Backend Streaming `GET/HEAD /api/v1/tenant/tickets/{id}/images/{type}` replace any local `/uploads/**` storage and align with `SecurityConfig` (`denyAll()` on `/uploads/**`) when integrating `vibecode` ↔ `main`.
2. **Module 4.7 — Violations (`FR-19`, Tab 5 `Vi phạm`):**
   - *On `vibecode`:* Entity `Violation` & `ViolationRepository` exist from Phase 1; `NotificationService.notifyViolationCreated(...)` is already implemented, deduplicated (`VIOLATION_CREATED:{violationId}`), and tested.
   - *On `origin/main` (teammate PR `#8`):* Teammates added `AdminViolationController`, while a dedicated Tenant violation read endpoint (`GET /api/v1/tenant/violations`, `GET /api/v1/tenant/violations/{id}` for `ACTIVE` & `CHECKED_OUT` per `FR-27 §1, §4`) should be verified/wired during final `vibecode` ↔ `main` integration, and `AdminViolationController`/service should invoke `NotificationService.notifyViolationCreated(...)`.
3. **Important `vibecode` ↔ `main` Integration Warning (Teammate PR `#8` Overlap):**
   - Teammate PR `#8` (`KTX-58` on `origin/main`) introduced a `TenantNotificationController` and `AdminReportController` on `main`. Before merging `vibecode` into `main`, the team **MUST** explicitly reconcile overlapping notification/report controllers, harmonize response envelopes (`ResponseFactory`), and unify OCI S3 private storage across teammate ticket/report controllers so no duplicate route mappings or Spring bean collisions occur.

---

## 5. Frontend Prototype Compatibility & Discrepancy Disposition Matrix

Inspected read-only at `/home/chinh/Projects/dorm-management-prototype` (`feature/backend-api-integration` @ `d87a76d`). Backend follows **SRS v3.4.1 FINAL** strictly; the Frontend adapter layer must reconcile these 5 discrepancies:

| ID | Discrepancy Area | Prototype Behavior (`d87a76d`) | Backend SRS v3.4.1 Contract | Disposition & Required FE Adapter Action |
|---|---|---|---|---|
| **P5-D01** | **Roommate Privacy Exposure** | `TenantPortalPage.tsx` filters full `tenants[]`/`contracts[]` client-side and exposes `roommate.id` | `GET /api/v1/tenant/portal/room-card` computes active roommates server-side and returns strictly `RoommateSummaryResponse { fullName, bedCode }` (zero `id`, phone, email, CCCD, debt) | **Backend Authoritative (`FE_ADAPTER_REQUIRED`):** Render roommates directly from `roomCard.currentRoom.roommates` using `bedCode` as React key. |
| **P5-D02** | **Floor & `remainingDays` Computation** | Hardcodes `"Chưa có thông tin tầng"` and calculates `daysRemaining` from browser `Date.now()` | Server returns exact `currentRoom.floor`, `effectiveEndDate` (incorporating latest `ContractRenewal`), clamped `remainingDays >= 0` (`Asia/Ho_Chi_Minh`), and `debtSummary` | **Backend Authoritative (`FE_ADAPTER_REQUIRED`):** Display server-computed `floor`, `effectiveEndDate`, `remainingDays`, and `debtSummary`. |
| **P5-D03** | **Notification Bell & Bulk Read** | Passes legacy unused `violations` prop to `NotificationsDrawer` and loops individual mark-read calls | Bell drawer queries `GET /api/v1/tenant/notifications` + `GET /unread-count`; single read uses `PATCH /{id}/read`; bulk read uses atomic `PATCH /read-all` | **Backend Authoritative (`FE_ADAPTER_REQUIRED`):** Wire bell badge to `/unread-count`, drawer list to `/notifications`, and "Đánh dấu tất cả đã đọc" to `PATCH /read-all`. |
| **P5-D04** | **Legacy Deposit / Transfer Modals** | `RoomPage.tsx` has legacy `pendingDeposit` banner & `RequestModal.tsx` | `BR-04 §1` & `FR-11` deferred — no online deposit invoice or room-transfer request endpoints in Phase 1 | **Backend Authoritative (`FE_ADAPTER_REQUIRED`):** Hide legacy deposit/transfer request UI; drive status banners from `hasActiveResidency`, `statusMessage`, and `debtSummary`. |
| **P5-D05** | **Client-Side Due Reminder Trigger** | `mockDormService.ts` triggers `checkDueReminders` manually in mock mode | Server runs `InvoiceReminderScheduler` daily (`0 0 8 * * *`, `Asia/Ho_Chi_Minh`) with `uq_notifications_dedupe_key` idempotency across `ACTIVE` & `CHECKED_OUT` `DEBT` invoices | **Backend Authoritative (`FE_ADAPTER_REQUIRED`):** Remove client-side reminder generation in API mode; poll or refresh `/unread-count` & `/notifications`. |

---

## 6. Verification Suites, Live `curl` Script Status & Preserved Deferred Risk Ledger

### 6.1. Phase 5 Verification Suites (`Task 5-4`)

Executed after final Task `5-4` edits on `feat/orca-phase5-tenant-portal`:
- **Full Offline Suite (`./mvnw test`):** `Tests run: 664, Failures: 0, Errors: 0, Skipped: 2` (**`662`** offline tests passed; the `2` skipped tests are opt-in live smoke tests `OciS3LiveSmokeTest` and `VietQrLiveConfigSmokeTest`).

| Test Suite | Count | Scope Verified |
|---|---|---|
| `OpenApiContractVerificationTest` | `1` | Live `GET /v3/api-docs` verification across Phase 2, Phase 3, Phase 4, Module 4.4, and all **5 Phase 5** endpoints (`TenantPortalController` + `TenantNotificationController`), strict absence of `/api/v1/admin/notification*` compose/broadcast routes, absence of `PUT /api/v1/admin/vehicles/{id}`, and absence of `httpMethod` OpenAPI parameter across all **9** streaming endpoints |
| `TenantPortalE2ETest` | `1` | Full PostgreSQL 16 + Redis Testcontainers + `InMemoryPrivateObjectStorage` + `MutableTestClock` E2E Phase 5 lifecycle (no class `@Transactional`): Day-01 onboarding of Tenant A & B → `FR-25` room card (`roomNumber`, `floor`, `bedCode`, `occupiedBeds`, `remainingDays`, `debtSummary`, strict reflection check `RoommateSummaryResponse == ["fullName", "bedCode"]`) + `INVOICE_ISSUED` → `VEHICLE_REGISTRATION_REJECTED`, `VEHICLE_CHANGE_REJECTED`, `VEHICLE_CHANGE_APPROVED` → `InvoiceReminderService` `INVOICE_DUE` (idempotent repeat skip) & `INVOICE_OVERDUE` → repeated `PAYMENT_PROOF_REJECTED` (2 distinct records with advancing clock) + `PAYMENT_CONFIRMED` → `VIOLATION_CREATED` public hook + dedupe → `markAsRead` idempotency + cross-tenant `404 NOTIFICATION_404` + `markAllAsRead` isolation → contract renewal (`effectiveEndDate` & `remainingDays`) → checkout while September invoice is `DEBT` → `CHECKED_OUT` `currentRoom = null` zero-leakage, Tenant B roommate list updated to empty, post-checkout overdue reminder + history access + debt settlement + `PAYMENT_CONFIRMED` |
| `TenantPortalSecurityIntegrationTest` | `5` | Live HTTP RBAC `401` Anonymous & `403` `MANAGER`/`TECHNICIAN` matrix across all 5 Phase 5 endpoints, strict HTTP JSON key assertion `["fullName", "bedCode"]` on `roommates`, `CHECKED_OUT` `currentRoom = null` parity, cross-tenant `404 NOTIFICATION_404`, and invalid `?sort=nonExistentField,asc` graceful `200` fallback |
| `TenantPortalControllerTest` | `3` | MockMvc routing, `@AuthenticationPrincipal` binding, `ACTIVE` & `CHECKED_OUT` envelopes, `404 TENANT_404` |
| `TenantNotificationControllerTest` | `5` | MockMvc `GET /notifications` filters (`unreadOnly`, `eventType`, `Pageable`), `GET /unread-count`, `PATCH /{id}/read` (`200` & `404 NOTIFICATION_404`), `PATCH /read-all` |
| `TenantPortalPostgresTest` | `2` | Real PostgreSQL `ACTIVE` room card with renewal effective end date, roommate ordering (`bedCode ASC, fullName ASC`), `occupiedBeds`, and `CHECKED_OUT` zero-leakage with debt continuity |
| `TenantPortalServiceImplTest` | `7` | Unit verification of active room card, renewal & clamped `remainingDays >= 0`, debt/overdue/pending summary math, `CHECKED_OUT` & missing-tenant paths |
| `NotificationPostgresTest` | `5` | Real PostgreSQL `uq_notifications_dedupe_key` deduplication, `InvoiceReminderService` `REQUIRES_NEW` isolation (no `25P02` abort), `CHECKED_OUT` reminder continuity, `markAsRead` idempotency & cross-tenant `404`, atomic bulk `markAllAsRead` |
| `NotificationServiceImplTest` | `4` | All 9 `NotificationEventType` templates & dedupe keys (including `notifyViolationCreated`), sort whitelist sanitization, and `markAsRead` / `markAllAsRead` |
| `InvoiceReminderSchedulerTest` | `2` | Scheduled cron `0 0 8 * * *` (`Asia/Ho_Chi_Minh`) wiring and `app.scheduler.enabled` gating |
| `DomainErrorCodeTest` & `AppExceptionHandlerDataIntegrityTest` | `7` + `28` | `NotificationErrorCode` (`NOTIFICATION_404`) and `uq_notifications_dedupe_key` constraint recognition |
| `OciS3LiveSmokeTest` | `1` *(live)* | `OCI_SMOKE_TEST_ENABLED=true ./mvnw test -Dtest=OciS3LiveSmokeTest` → **`1 / 1`** passed |
| `VietQrLiveConfigSmokeTest` | `1` *(live)* | `VIETQR_SMOKE_TEST_ENABLED=true ./mvnw test -Dtest=VietQrLiveConfigSmokeTest` → **`1 / 1`** passed (ZERO secrets printed) |

### 6.2. Live `curl` Runtime Verification Script Status

- **Script:** [phase-5-tenant-portal-verification.sh](curl/phase-5-tenant-portal-verification.sh) (`chmod +x` applied)
- **Syntax Check:** `bash -n docs/audits/curl/phase-5-tenant-portal-verification.sh` → **PASS** (exit code `0`)
- **Status:** **`SCRIPTED & READY`** — exercises anonymous `401`, optional Manager `403`, Tenant CCCD login, all **5 Phase 5 endpoints** (including strict `jq` check that `roommates[]` keys equal `["bedCode","fullName"]`, invalid `?sort` `200` fallback, `404 NOTIFICATION_404`, `PATCH /{id}/read`, and `PATCH /read-all`) plus reused Phase 2/3/4 endpoints (`users/me`, `contracts`, `invoices`, `vehicles`), with zero hardcoded credentials. Execute against a running backend instance by exporting `BASE_URL`, `TENANT_CCCD`, and `TENANT_PASSWORD` (plus optional `MANAGER_EMAIL` / `MANAGER_PASSWORD`).

### 6.3. Preserved Phase 2 Deferred Findings Ledger (Untouched)

The following Phase 2 findings remain explicitly **`DEFERRED / ACCEPTED RISK`** per owner decision and were **NOT** modified in Phase 3A, Phase 3B, Phase 4, Module 4.4, or Phase 5 (`5-1`..`5-4`):
- **`F-01` (`DEFERRED / ACCEPTED RISK`):** Old-email password recovery challenge race vs. Manager email correction (`PasswordRecoveryServiceImpl`).
- **`F-04` (`DEFERRED / ACCEPTED RISK`):** Non-atomic Redis login failure counter/TTL/lock (`LoginAttemptServiceImpl`).
- **`F-06` (`DEFERRED / ACCEPTED RISK`):** Non-atomic missing Redis session generation initialization (`UserTokenInvalidationServiceImpl`).
- **`F-07` (`DEFERRED / ACCEPTED RISK`):** Undelivered OTP challenge retained in Redis after email delivery failure (`PasswordRecoveryServiceImpl`).
