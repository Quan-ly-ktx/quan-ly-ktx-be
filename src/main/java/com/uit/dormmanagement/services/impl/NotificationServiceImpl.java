package com.uit.dormmanagement.services.impl;

import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.notification.MarkAllNotificationsReadResponse;
import com.uit.dormmanagement.dtos.response.notification.TenantNotificationResponse;
import com.uit.dormmanagement.dtos.response.notification.UnreadNotificationCountResponse;
import com.uit.dormmanagement.entities.Contract;
import com.uit.dormmanagement.entities.Invoice;
import com.uit.dormmanagement.entities.Notification;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.Vehicle;
import com.uit.dormmanagement.entities.VehicleChangeRequest;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.PaymentMethod;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.NotificationErrorCode;
import com.uit.dormmanagement.exceptions.error.TenantErrorCode;
import com.uit.dormmanagement.repositories.NotificationRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.services.NotificationService;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

  private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "eventType", "readAt");
  private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt");
  private static final int DEFAULT_PAGE_SIZE = 20;

  private final Clock clock;
  private final NotificationRepository notificationRepository;
  private final TenantRepository tenantRepository;

  @Override
  @Transactional(readOnly = true)
  public PageResponse<TenantNotificationResponse> getMyNotifications(
      UUID tenantUserId, boolean unreadOnly, NotificationEventType eventType, Pageable pageable) {
    Tenant tenant = resolveTenant(tenantUserId);
    Pageable effectivePageable = sanitizePageable(pageable);
    Page<Notification> page =
        notificationRepository.findByTenantWithFilters(
            tenant.getId(), unreadOnly, eventType, effectivePageable);
    return PageResponse.from(page.map(this::toResponse));
  }

  @Override
  @Transactional(readOnly = true)
  public TenantNotificationResponse getNotificationById(UUID tenantUserId, UUID notificationId) {
    Tenant tenant = resolveTenant(tenantUserId);
    if (notificationId == null) {
      throw new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND);
    }
    Notification notification =
        notificationRepository
            .findByIdAndTenantId(notificationId, tenant.getId())
            .orElseThrow(() -> new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));
    return toResponse(notification);
  }

  @Override
  @Transactional(readOnly = true)
  public UnreadNotificationCountResponse getUnreadCount(UUID tenantUserId) {
    Tenant tenant = resolveTenant(tenantUserId);
    long unreadCount = notificationRepository.countByTenantIdAndReadAtIsNull(tenant.getId());
    return UnreadNotificationCountResponse.builder().unreadCount(unreadCount).build();
  }

  @Override
  @Transactional
  public TenantNotificationResponse markAsRead(UUID tenantUserId, UUID notificationId) {
    Tenant tenant = resolveTenant(tenantUserId);
    if (notificationId == null) {
      throw new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND);
    }
    Notification notification =
        notificationRepository
            .findByIdAndTenantId(notificationId, tenant.getId())
            .orElseThrow(() -> new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));

    if (notification.getReadAt() == null) {
      notification.setReadAt(Instant.now(clock));
      notification = notificationRepository.save(notification);
    }
    return toResponse(notification);
  }

  @Override
  @Transactional
  public MarkAllNotificationsReadResponse markAllAsRead(UUID tenantUserId) {
    Tenant tenant = resolveTenant(tenantUserId);
    int updated = notificationRepository.markAllAsReadForTenant(tenant.getId(), Instant.now(clock));
    return MarkAllNotificationsReadResponse.builder().updatedCount(updated).build();
  }

  @Override
  @Transactional
  public void notifyInvoiceIssued(Invoice invoice) {
    Tenant tenant = requireInvoiceTenant(invoice);
    String dedupeKey = "INVOICE_ISSUED:" + invoice.getId();
    String title = "Thông báo phát hành hóa đơn tiền thuê";
    String body =
        "Hóa đơn "
            + invoice.getInvoiceCode()
            + " kỳ "
            + invoice.getBillingPeriod()
            + " số tiền "
            + formatCurrency(invoice.getAmount())
            + " VNĐ đã được phát hành. Hạn thanh toán: "
            + invoice.getDueOn()
            + ".";
    createIfAbsent(tenant, NotificationEventType.INVOICE_ISSUED, title, body, dedupeKey);
  }

  @Override
  @Transactional
  public void notifyPaymentConfirmed(Invoice invoice, PaymentMethod paymentMethod) {
    Tenant tenant = requireInvoiceTenant(invoice);
    if (paymentMethod == null) {
      throw new IllegalArgumentException("paymentMethod must not be null");
    }
    String dedupeKey = "PAYMENT_CONFIRMED:" + invoice.getId();
    String title = "Xác nhận thanh toán hóa đơn";
    String methodLabel = paymentMethod == PaymentMethod.CASH ? "Tiền mặt" : "Chuyển khoản VietQR";
    String body =
        "Hóa đơn "
            + invoice.getInvoiceCode()
            + " kỳ "
            + invoice.getBillingPeriod()
            + " số tiền "
            + formatCurrency(invoice.getAmount())
            + " VNĐ đã được xác nhận thanh toán bằng "
            + methodLabel
            + ".";
    createIfAbsent(tenant, NotificationEventType.PAYMENT_CONFIRMED, title, body, dedupeKey);
  }

  @Override
  @Transactional
  public void notifyPaymentProofRejected(Invoice invoice, Instant rejectedProofSubmittedAt) {
    Tenant tenant = requireInvoiceTenant(invoice);
    Instant timestamp =
        rejectedProofSubmittedAt != null ? rejectedProofSubmittedAt : Instant.now(clock);
    String dedupeKey = "PAYMENT_PROOF_REJECTED:" + invoice.getId() + ":" + timestamp.toEpochMilli();
    String title = "Minh chứng thanh toán bị từ chối";
    String body =
        "Minh chứng thanh toán cho hóa đơn "
            + invoice.getInvoiceCode()
            + " đã bị từ chối. Vui lòng kiểm tra và gửi lại minh chứng hợp lệ.";
    createIfAbsent(tenant, NotificationEventType.PAYMENT_PROOF_REJECTED, title, body, dedupeKey);
  }

  @Override
  @Transactional
  public void notifyVehicleRegistrationRejected(Vehicle vehicle, String reason) {
    if (vehicle == null || vehicle.getId() == null || vehicle.getTenant() == null) {
      throw new IllegalArgumentException(
          "vehicle, vehicle.id, and vehicle.tenant must not be null");
    }
    String dedupeKey = "VEHICLE_REGISTRATION_REJECTED:" + vehicle.getId();
    String title = "Đăng ký phương tiện bị từ chối";
    String safeReason = normalizeReason(reason);
    String vehicleDescriptor =
        hasText(vehicle.getLicensePlate())
            ? "biển số " + vehicle.getLicensePlate().trim()
            : safeText(vehicle.getBrand(), "phương tiện")
                + " ("
                + safeText(vehicle.getColor(), "không rõ màu")
                + ")";
    String body =
        "Yêu cầu đăng ký phương tiện "
            + vehicleDescriptor
            + " bị từ chối. Lý do: "
            + safeReason
            + ".";
    createIfAbsent(
        vehicle.getTenant(),
        NotificationEventType.VEHICLE_REGISTRATION_REJECTED,
        title,
        body,
        dedupeKey);
  }

  @Override
  @Transactional
  public void notifyVehicleChangeApproved(VehicleChangeRequest request, Vehicle newVehicle) {
    if (request == null || request.getId() == null || request.getTenant() == null) {
      throw new IllegalArgumentException(
          "request, request.id, and request.tenant must not be null");
    }
    String dedupeKey = "VEHICLE_CHANGE_APPROVED:" + request.getId();
    String title = "Yêu cầu đổi thông tin phương tiện đã được duyệt";
    String preservedCardCode =
        newVehicle != null && hasText(newVehicle.getCardCode())
            ? newVehicle.getCardCode().trim()
            : (request.getCurrentVehicle() != null
                    && hasText(request.getCurrentVehicle().getCardCode())
                ? request.getCurrentVehicle().getCardCode().trim()
                : "");
    String plateInfo =
        newVehicle != null && hasText(newVehicle.getLicensePlate())
            ? " (biển số " + newVehicle.getLicensePlate().trim() + ")"
            : "";
    String cardSuffix =
        hasText(preservedCardCode)
            ? " Mã thẻ xe " + preservedCardCode + " được giữ nguyên và tiếp tục có hiệu lực."
            : " Thẻ xe vật lý hiện tại được giữ nguyên và tiếp tục có hiệu lực.";
    String body = "Yêu cầu đổi thông tin phương tiện" + plateInfo + " đã được duyệt." + cardSuffix;
    createIfAbsent(
        request.getTenant(), NotificationEventType.VEHICLE_CHANGE_APPROVED, title, body, dedupeKey);
  }

  @Override
  @Transactional
  public void notifyVehicleChangeRejected(VehicleChangeRequest request, String reason) {
    if (request == null || request.getId() == null || request.getTenant() == null) {
      throw new IllegalArgumentException(
          "request, request.id, and request.tenant must not be null");
    }
    String dedupeKey = "VEHICLE_CHANGE_REJECTED:" + request.getId();
    String title = "Yêu cầu đổi thông tin phương tiện bị từ chối";
    String body = "Yêu cầu đổi phương tiện bị từ chối. Lý do: " + normalizeReason(reason) + ".";
    createIfAbsent(
        request.getTenant(), NotificationEventType.VEHICLE_CHANGE_REJECTED, title, body, dedupeKey);
  }

  @Override
  @Transactional
  public void notifyViolationCreated(
      Tenant tenant,
      UUID violationId,
      String violationCode,
      ViolationType violationType,
      ViolationLevel violationLevel,
      LocalDate occurredOn,
      BigDecimal fineAmount,
      String note) {
    if (tenant == null || tenant.getId() == null) {
      throw new IllegalArgumentException("tenant and tenant.id must not be null");
    }
    if (violationId == null) {
      throw new IllegalArgumentException("violationId must not be null");
    }
    if (!hasText(violationCode)) {
      throw new IllegalArgumentException("violationCode must not be blank");
    }
    if (occurredOn == null) {
      throw new IllegalArgumentException("occurredOn must not be null");
    }

    String dedupeKey = "VIOLATION_CREATED:" + violationId;
    String title = "Ghi nhận vi phạm nội quy ký túc xá";
    StringBuilder body = new StringBuilder();
    body.append("Biên bản vi phạm ").append(violationCode.trim());
    if (violationType != null) {
      body.append(" (").append(violationType.getDisplayName()).append(")");
    }
    if (violationLevel != null) {
      body.append(", mức độ ").append(violationLevel.getDisplayName());
    }
    body.append(", ngày xảy ra ").append(occurredOn);
    if (fineAmount != null && fineAmount.compareTo(BigDecimal.ZERO) > 0) {
      body.append(", tiền phạt ").append(formatCurrency(fineAmount)).append(" VNĐ");
    }
    body.append(" đã được ghi nhận.");
    if (hasText(note)) {
      body.append(" Ghi chú: ").append(note.trim()).append(".");
    }

    createIfAbsent(
        tenant, NotificationEventType.VIOLATION_CREATED, title, body.toString(), dedupeKey);
  }

  @Override
  @Transactional
  public boolean createIfAbsent(
      Tenant tenant, NotificationEventType eventType, String title, String body, String dedupeKey) {
    if (tenant == null || tenant.getId() == null) {
      throw new IllegalArgumentException("tenant and tenant.id must not be null");
    }
    if (eventType == null) {
      throw new IllegalArgumentException("eventType must not be null");
    }
    if (!hasText(title)) {
      throw new IllegalArgumentException("title must not be blank");
    }
    if (!hasText(body)) {
      throw new IllegalArgumentException("body must not be blank");
    }

    String normalizedDedupeKey = hasText(dedupeKey) ? dedupeKey.trim() : null;
    if (normalizedDedupeKey != null
        && notificationRepository.existsByDedupeKey(normalizedDedupeKey)) {
      log.debug("Skipped duplicate notification for dedupeKey={}", normalizedDedupeKey);
      return false;
    }

    Notification notification =
        Notification.builder()
            .tenant(tenant)
            .eventType(eventType)
            .title(title.trim())
            .body(body.trim())
            .dedupeKey(normalizedDedupeKey)
            .build();
    notificationRepository.saveAndFlush(notification);
    return true;
  }

  @Override
  @Transactional
  public void createNotification(
      UUID tenantId, NotificationEventType eventType, String title, String body, String dedupeKey) {
    if (tenantId == null) {
      throw new BaseAppException(TenantErrorCode.TENANT_NOT_FOUND);
    }
    Tenant tenant =
        tenantRepository
            .findById(tenantId)
            .orElseThrow(() -> new BaseAppException(TenantErrorCode.TENANT_NOT_FOUND));
    createIfAbsent(tenant, eventType, title, body, dedupeKey);
  }

  public static String formatCurrency(BigDecimal amount) {
    BigDecimal effective = amount != null ? amount : BigDecimal.ZERO;
    DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
    symbols.setGroupingSeparator('.');
    DecimalFormat formatter = new DecimalFormat("#,##0", symbols);
    return formatter.format(effective);
  }

  private Tenant resolveTenant(UUID tenantUserId) {
    if (tenantUserId == null) {
      throw new BaseAppException(TenantErrorCode.TENANT_NOT_FOUND);
    }
    return tenantRepository
        .findByUserId(tenantUserId)
        .orElseThrow(() -> new BaseAppException(TenantErrorCode.TENANT_NOT_FOUND));
  }

  private static Tenant requireInvoiceTenant(Invoice invoice) {
    if (invoice == null || invoice.getId() == null) {
      throw new IllegalArgumentException("invoice and invoice.id must not be null");
    }
    Contract contract = invoice.getContract();
    Tenant tenant = contract != null ? contract.getTenant() : null;
    if (tenant == null || tenant.getId() == null) {
      throw new IllegalArgumentException("invoice contract and tenant must not be null");
    }
    return tenant;
  }

  private static Pageable sanitizePageable(Pageable pageable) {
    if (pageable == null || pageable.isUnpaged()) {
      return PageRequest.of(0, DEFAULT_PAGE_SIZE, DEFAULT_SORT);
    }
    int pageNumber = Math.max(pageable.getPageNumber(), 0);
    int pageSize = pageable.getPageSize() > 0 ? pageable.getPageSize() : DEFAULT_PAGE_SIZE;
    List<Sort.Order> safeOrders =
        pageable.getSort().stream()
            .filter(order -> ALLOWED_SORT_FIELDS.contains(order.getProperty()))
            .toList();
    Sort effectiveSort = safeOrders.isEmpty() ? DEFAULT_SORT : Sort.by(safeOrders);
    return PageRequest.of(pageNumber, pageSize, effectiveSort);
  }

  private TenantNotificationResponse toResponse(Notification notification) {
    Instant readAt = notification.getReadAt();
    return TenantNotificationResponse.builder()
        .id(notification.getId())
        .eventType(notification.getEventType())
        .title(notification.getTitle())
        .body(notification.getBody())
        .read(readAt != null)
        .readAt(readAt)
        .createdAt(notification.getCreatedAt())
        .build();
  }

  private static String normalizeReason(String reason) {
    return hasText(reason) ? reason.trim() : "Không có lý do cụ thể";
  }

  private static String safeText(String value, String fallback) {
    return hasText(value) ? value.trim() : fallback;
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }
}
