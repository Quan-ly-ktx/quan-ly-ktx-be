# Thiết kế Bộ Unit Test cho Phân hệ 4.6, 4.7 và 4.8

**Ngày:** 2026-12-26  
**Nhánh Git:** `test/add-unit-tests`  
**Phạm vi tài liệu tham chiếu:** `docs/SRS.md` (v3.4.1 — mục 4.6, 4.7, 4.8), `docs/ARCHITECTURE.md`  
**Kích cỡ công việc:** Thay đổi có phạm vi rõ ràng (bổ sung unit test cho 3 phân hệ đã triển khai xong, không thay đổi mã nguồn ứng dụng).

---

## 1. Mục tiêu và Lý do

Dự án đã hoàn tất phần tính năng và chuẩn bị báo cáo. Các phân hệ 4.1–4.5 đã có độ phủ unit test tốt, nhưng 3 phân hệ **4.6 (Điều phối sự cố & kỹ thuật)**, **4.7 (Kỷ luật & vi phạm)** và **4.8 (Thống kê & Dashboard)** hiện chưa có bộ unit test nào trong `src/test`.

Mục tiêu của đợt này là bổ sung bộ unit test đầy đủ, chạy nhanh, ổn định và pass xanh hoàn toàn khớp với hành vi mã nguồn hiện hành để hoàn thiện dự án cho buổi báo cáo, đồng thời lưu lại danh sách các lỗi/sai lệch đã phát hiện giữa code hiện tại với SRS/DB schema để nhóm xử lý riêng sau nếu cần.

## 2. Phạm vi (Goals / Non-Goals / Anti-Goals)

### Goals
- Bao phủ unit test cho toàn bộ Service, Code Generator, Controller và ErrorCode của 3 phân hệ 4.6, 4.7, 4.8 theo đúng pattern đang dùng trong repo (`@ExtendWith(MockitoExtension.class)` + AssertJ cho Service/Generator/ErrorCode, `MockMvcBuilders.standaloneSetup` + `AppExceptionHandler` + `ResponseFactory` cho Controller).
- Mọi test chạy độc lập, không phụ thuộc Docker/PostgreSQL/Redis/OCI S3, vượt qua `./mvnw spotless:check` (Google Java Format).
- Chia nhỏ commit rõ ràng, có ý nghĩa theo từng phân hệ và từng lớp kiểm thử (không dồn `git add .`).

### Non-Goals
- Không sửa bất kỳ file nào trong `src/main/**` hoặc `V1__clean_baseline.sql`.
- Không viết Postgres/Redis Testcontainers integration test hay E2E test cho 3 phân hệ này.
- Không bổ sung các tính năng/endpoint còn thiếu so với SRS v3.4.1 (ví dụ endpoint Tenant xem vi phạm hay 4 biểu đồ năm FR-20).

### Anti-Goals
- Không tạo test giòn phụ thuộc thời gian thực dễ flaky (lệch ngày/giờ cục bộ).
- Không viết assertion ảo cho hành vi mà code hiện tại không triển khai (khiến test fail khi chạy báo cáo).

## 3. Các hướng đã cân nhắc (Approaches)

- **Loại trừ — Integration Test với Testcontainers/PostgreSQL:** Không phải unit test, chậm, phụ thuộc Docker và sẽ thất bại ngay do các lỗi constraint giữa code hiện hành và `V1__clean_baseline.sql` (ví dụ `TICKET_*` chưa có trong `CHECK` của bảng `notifications`).
- **Hướng B — Tối giản (chỉ Service + Code Generator):** Chỉ viết 5 file (`TicketServiceImplTest`, `ViolationServiceImplTest`, `ReportServiceImplTest`, 2 `Secure*CodeGeneratorTest`). Nhanh nhưng thiếu kiểm thử tầng Controller (route, DTO `@Valid`, JSON envelope, multipart, Excel download headers) và ErrorCode so với các phân hệ 4.1–4.5.
- **Hướng A (Đã chọn) — Đầy đủ Unit Test theo chuẩn toàn repo (Service + Code Generator + Standalone MockMvc Controller + ErrorCode):** Đồng bộ 100% kiến trúc test của dự án, bao phủ cả nghiệp vụ lẫn hợp đồng REST/validation/export mà vẫn chạy nhanh không cần hạ tầng ngoài.

## 4. Thiết kế Chi tiết các Tệp Test

### 4.1. ErrorCode (Mở rộng `DomainErrorCodeTest`)
- **Tệp:** `src/test/java/com/uit/dormmanagement/exceptions/DomainErrorCodeTest.java`
- Bổ sung 2 test method xác minh `TicketErrorCode` (11 mã, prefix `TICKET_`, không trùng, HTTP status và message hợp lệ) và `ViolationErrorCode` (6 mã, prefix `VIOLATION_`, không trùng, HTTP status và message hợp lệ).

### 4.2. Phân hệ 4.6 — Điều phối sự cố & kỹ thuật (FR-17, FR-18)
1. **`src/test/java/com/uit/dormmanagement/services/SecureTicketCodeGeneratorTest.java`**
   - Định dạng `TK-yyMMdd-xxxx`, tăng tuần tự, vòng lại `0001` khi vượt `9999`.
2. **`src/test/java/com/uit/dormmanagement/services/TicketServiceImplTest.java`**
   - `getTickets`: truyền filter, trim search, chuỗi rỗng/khoảng trắng chuyển thành `null`, map `TicketSummaryResponse` (có và không có `assigneeStaff`/`bed`).
   - `getTicketById`: thành công & ném `TICKET_NOT_FOUND`.
   - `createTicket`: thành công không/có `bed` và không/có `assigneeStaff` (khớp hành vi hiện tại giữ `UNASSIGNED`), sinh thông báo `TICKET_CREATED`, retry khi trùng mã và ném `IllegalStateException` sau >10 lần trùng; các nhánh lỗi `ROOM_NOT_FOUND`, `BED_NOT_FOUND` (không tồn tại hoặc khác phòng), `REPORTER_NOT_FOUND`, `INVALID_ASSIGNEE` (không tồn tại hoặc `LOCKED`).
   - `createTenantTicket`: kiểm tra `REPORTER_NOT_FOUND`, không có active contract / sai phòng / sai giường → `TENANT_ROOM_ACCESS_DENIED`; tạo thành công không ảnh hoặc có upload ảnh JPEG/PNG/WEBP vào `PrivateObjectStorage` + đăng ký `TransactionSynchronization` xóa object khi rollback; kiểm tra lỗi ảnh quá 5MB (`REPORT_IMAGE_SIZE_EXCEEDED`), sai phần mở rộng / sai MIME khai báo / sai magic bytes (`UNSUPPORTED_REPORT_IMAGE_FORMAT`), và lỗi `IOException` (`INTERNAL_SERVER_ERROR`).
   - `getTenantTickets` & `getTenantTicketById`: phân trang, chi tiết thuộc tenant, lỗi `REPORTER_NOT_FOUND` / `TICKET_NOT_FOUND`.
   - `getTechnicianTickets` & `getTechnicianTicketById`: resolve technician (lỗi `INVALID_ASSIGNEE` nếu không tồn tại / sai role / không `ACTIVE`), lọc có/không `status`, lỗi `TICKET_NOT_FOUND`.
   - `startTechnicianTicket`: khóa bi-quan `findByIdForUpdate`, kiểm tra đúng assignee (`TICKET_NOT_FOUND` nếu chưa gán hoặc gán người khác), chặn khi đã `COMPLETED` (`TICKET_INVALID_STATUS_TRANSITION`), chuyển `IN_PROGRESS` và tạo notification `TICKET_STATUS_UPDATED`.
   - `completeTechnicianTicket`: kiểm tra assignee & chặn nếu đã `COMPLETED`; trim `resolutionNotes`, lưu optional `resolutionImageFileKey`, chuyển `COMPLETED` + `resolvedAt`, lưu `TicketReplacementPart` khi có `parts` (và không lưu khi rỗng/`null`), tạo notification `TICKET_RESOLVED`.
   - `assignTicket`: thành công từ `UNASSIGNED` và `ASSIGNED`, chặn từ `IN_PROGRESS`/`COMPLETED` (`TICKET_INVALID_STATUS_TRANSITION`), lỗi `INVALID_ASSIGNEE` (không tìm thấy hoặc `LOCKED`), tạo notification `TICKET_STATUS_UPDATED`.
   - `updateTicket`: cập nhật `assigneeStaff` (tự chuyển `UNASSIGNED → ASSIGNED`, giữ nguyên trạng thái nếu đã `ASSIGNED`/`IN_PROGRESS`), cập nhật `deadlineAt`, lỗi `INVALID_ASSIGNEE` / `TICKET_NOT_FOUND`.
   - `updateTicketStatus`: chuyển trạng thái hợp lệ, tự gán `resolvedAt` khi sang `COMPLETED`, chặn khi hiện tại là `COMPLETED`, gửi notification.
   - `addResolution`: cập nhật `resolutionNotes`, `resolutionImageFileKey`, `deadlineAt`; tự chuyển `COMPLETED` + `resolvedAt` khi `resolutionNotes` không rỗng; chặn khi đã `COMPLETED`; gửi notification `TICKET_RESOLVED`.
3. **Controller Tests (tách 3 file rõ ràng theo đúng 3 Controller — lựa chọn đã chốt):**
   - `src/test/java/com/uit/dormmanagement/controllers/AdminTicketControllerTest.java`
   - `src/test/java/com/uit/dormmanagement/controllers/TechnicianTicketControllerTest.java`
   - `src/test/java/com/uit/dormmanagement/controllers/TenantTicketControllerTest.java`
   - Kiểm tra đủ route, HTTP status (`200`/`201`), JSON envelope (`SingleResponse`/`PageResponse`), `@Valid` DTO (`400 WEB_400_VAL`), `multipart/form-data` upload ở `TenantTicketController`, `@JsonAlias("resolutionNote")` ở `CompleteTechnicianTicketRequest`, mapping `BaseAppException` qua `AppExceptionHandler`, và kiểm tra metadata `@PreAuthorize` đúng role (`MANAGER`, `TECHNICIAN`, `TENANT`).

### 4.3. Phân hệ 4.7 — Kỷ luật & Vi phạm (FR-19)
1. **`src/test/java/com/uit/dormmanagement/services/SecureViolationCodeGeneratorTest.java`**
   - Định dạng `VP-yyMMdd-xxxx`, tăng tuần tự, vòng lại `0001` khi vượt `9999`.
2. **`src/test/java/com/uit/dormmanagement/services/ViolationServiceImplTest.java`**
   - `getViolations`: truyền filter, trim `search`, chuỗi rỗng thành `null`, map `ViolationSummaryResponse`.
   - `getViolationById`: thành công & `VIOLATION_NOT_FOUND`.
   - `createViolation`: thành công với `fineAmount == null` (mặc định `BigDecimal.ZERO`, notification không kèm đoạn phạt tiền) và `fineAmount > 0` (notification có kèm `, phạt ... VNĐ`), retry khi trùng mã và ném `IllegalStateException` sau >10 lần; lỗi `TENANT_NOT_FOUND`, `STAFF_NOT_FOUND` (không tồn tại hoặc user không `ACTIVE`).
   - `updateViolation`: cập nhật toàn bộ field hoặc từng field lẻ (giữ nguyên field null), lỗi `VIOLATION_NOT_FOUND`.
   - `deleteViolation`: khóa `findByIdForUpdate` và xóa thành công; lỗi `VIOLATION_NOT_FOUND`.
3. **`src/test/java/com/uit/dormmanagement/controllers/AdminViolationControllerTest.java`**
   - Kiểm tra 5 endpoints (`GET`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}`), HTTP status (`200`/`201`), envelope (`SingleResponse`/`PageResponse`/`SuccessResponse`), `@Valid` cho `CreateViolationRequest`/`UpdateViolationRequest`, mapping `ViolationErrorCode` (`404`), và `@PreAuthorize("hasRole('MANAGER')")`.

### 4.4. Phân hệ 4.8 — Thống kê & Dashboard (FR-20)
1. **`src/test/java/com/uit/dormmanagement/services/ReportServiceImplTest.java`**
   - `getDashboardStatistics`: tính toán đầy đủ khi có dữ liệu (phòng, giường, tỷ lệ lấp đầy làm tròn 2 chữ số, tenant, hóa đơn tháng hiện tại, nợ `DEBT`, ticket `UNASSIGNED + ASSIGNED`, ticket quá hạn, vi phạm tháng hiện tại) và trường hợp rỗng (`occupancyRate = 0.0`, `BigDecimal.ZERO`).
   - `getOccupancyReport`: lọc theo `floor` và không lọc (`null`), loại phòng đã `archivedAt != null`, gom nhóm `byFloor` (sort theo tầng) và `byRoomType` (4/6/8 giường, `averagePrice` làm tròn `HALF_UP`), trường hợp không có phòng.
   - `getRevenueReport`: khoảng thời gian tường minh và mặc định (12 tháng gần nhất khi `null`), tính `totalRevenue`, `collectedRevenue`, `outstandingDebt`, `averageRevenuePerRoom` (có phòng và 0 phòng), lấp đầy đủ các tháng `byMonth` kể cả tháng không có hóa đơn, và gom `byStatus`.
   - `getViolationReport`: khoảng thời gian tường minh và mặc định, tính `totalViolations`, `totalFineAmount`, `collectedFineAmount = 0`, gom `byType`, `byLevel`, `byMonth`, `topViolators` (sort giảm dần theo số vi phạm và giới hạn top 10).
   - `getTicketReport`: khoảng thời gian tường minh và mặc định, đếm `total`/`open`/`inProgress`/`completed`/`overdue`, tính `averageResolutionTimeHours` (có và không có phiếu hoàn thành), gom `byCategory`/`byPriority`/`byStatus`/`byMonth` và `technicianWorkload` (sort giảm dần theo `assignedTickets`, bỏ qua phiếu chưa gán).
   - `getTenantReport`: đếm `totalTenants`/`activeTenants`, đếm hợp đồng hết hạn trong 30 ngày và 7 ngày (loại hợp đồng đã qua ngày hoặc >30 ngày), gom `byStatus`, `byFloor` (tính `averageMonthlyRent`), và `upcomingExpiries` (sort tăng dần theo `endDate`).
   - `exportReport`: kiểm tra cả 6 `ReportType` (`DASHBOARD`, `OCCUPANCY`, `REVENUE`, `VIOLATIONS`, `TICKETS`, `TENANTS`), mở lại `byte[]` bằng `XSSFWorkbook` xác nhận đúng tên sheet, header in đậm và dữ liệu các dòng.
2. **`src/test/java/com/uit/dormmanagement/controllers/AdminReportControllerTest.java`**
   - Kiểm tra 6 GET endpoints (`/dashboard`, `/occupancy`, `/revenue`, `/violations`, `/tickets`, `/tenants`) với tham số tùy chọn & envelope `SingleResponse`, cùng `/export` kiểm tra `Content-Disposition` (`attachment; filename="<type>-<yyyy-MM-dd>.xlsx"`), `Content-Type` Excel, `Content-Length`, nội dung trả về, lỗi thiếu `type` (`400`), và `@PreAuthorize("hasRole('MANAGER')")`.

## 5. Kế hoạch Chia nhỏ Commit (Granular Commits)

Mỗi commit đi kèm chạy test tương ứng và `./mvnw spotless:apply`:
1. `docs(spec): add unit test design for modules 4.6, 4.7, and 4.8`
2. `test(exceptions): add TicketErrorCode and ViolationErrorCode coverage to DomainErrorCodeTest`
3. `test(ticket): add unit tests for TicketServiceImpl and SecureTicketCodeGenerator`
4. `test(ticket): add standalone MockMvc unit tests for Admin, Technician, and Tenant ticket controllers`
5. `test(violation): add unit tests for ViolationServiceImpl, SecureViolationCodeGenerator, and AdminViolationController`
6. `test(report): add unit tests for ReportServiceImpl and AdminReportController`

*(Các commit có thể tách nhỏ thêm nếu cần trong kế hoạch chi tiết ở bước tiếp theo.)*

## 6. Ghi nhận Lỗi / Sai lệch Code Chính (Chưa sửa theo yêu cầu)

Các lỗi sau đã được phát hiện khi đọc code và báo lại cho chủ dự án; bộ test ở nhánh này cố ý kiểm chứng hành vi hiện hành để phục vụ báo cáo mà không sửa `src/main`:
- **4.6 Ticket:** `createTicket` giữ `status = UNASSIGNED` dù có `assigneeStaff`; dùng `NotificationEventType.TICKET_*` chưa có trong `CHECK` constraint bảng `notifications`; `validateStatusTransition` chỉ chặn `COMPLETED`; `assignTicket` không cho gán lại khi `IN_PROGRESS`; `updateTicket` không chặn phiếu `COMPLETED` và thiếu cập nhật `priority`; hoàn thành phiếu không bắt buộc `resolutionImageFileKey`; danh sách Technician chưa sort theo thứ tự ưu tiên SRS FR-18.
- **4.7 Violation:** `createViolation` chưa kiểm tra Tenant `ACTIVE`, chưa kiểm tra staff role `MANAGER`, chưa validate `fineAmount` khớp `level` theo `ck_violations_fine_amount`; còn tồn tại API xóa vật lý `DELETE`; thiếu API cho Tenant xem lịch sử vi phạm cá nhân.
- **4.8 Report:** `getDashboardStatistics` tính sai `occupiedRooms`/`vacantRooms`, thiếu `IN_PROGRESS` trong `openTickets`, tính `collectedRevenueThisMonth` nhưng không trả về, `bedRepository.findAll()` không loại phòng đã archive, `totalOutstandingDebt` không lọc quá hạn, và bộ API hiện tại chưa khớp cấu trúc 4 biểu đồ năm trong FR-20 v3.4.

## 7. Phần để lại cho Bước Triển khai

- Chi tiết dữ liệu fixture giả lập, cấu trúc helper dựng entity/DTO dùng chung trong từng file test.
- Xác minh chạy sạch toàn bộ unit test mới (và `DomainErrorCodeTest`) qua `./mvnw test -Dtest=...` và kiểm tra format `./mvnw spotless:check` trước khi hoàn tất.
