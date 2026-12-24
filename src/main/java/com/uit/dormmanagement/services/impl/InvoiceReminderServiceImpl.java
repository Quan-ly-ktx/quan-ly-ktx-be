package com.uit.dormmanagement.services.impl;

import com.uit.dormmanagement.configs.TimeConfig;
import com.uit.dormmanagement.dtos.response.notification.InvoiceReminderRunResponse;
import com.uit.dormmanagement.entities.Invoice;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.enums.InvoiceStatus;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.exceptions.DataIntegrityViolationClassifier;
import com.uit.dormmanagement.repositories.InvoiceRepository;
import com.uit.dormmanagement.services.InvoiceReminderService;
import com.uit.dormmanagement.services.NotificationService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class InvoiceReminderServiceImpl implements InvoiceReminderService {

  private final InvoiceRepository invoiceRepository;
  private final NotificationService notificationService;
  private final Clock clock;
  private final TransactionTemplate readOnlyTemplate;
  private final TransactionTemplate requiresNewTemplate;

  public InvoiceReminderServiceImpl(
      InvoiceRepository invoiceRepository,
      NotificationService notificationService,
      Clock clock,
      PlatformTransactionManager transactionManager) {
    this.invoiceRepository = invoiceRepository;
    this.notificationService = notificationService;
    this.clock = clock;

    this.readOnlyTemplate = new TransactionTemplate(transactionManager);
    this.readOnlyTemplate.setReadOnly(true);

    this.requiresNewTemplate = new TransactionTemplate(transactionManager);
    this.requiresNewTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.requiresNewTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
  }

  @Override
  public InvoiceReminderRunResponse generateDueAndOverdueReminders() {
    LocalDate today = LocalDate.now(clock.withZone(TimeConfig.DORM_ZONE));
    List<UUID> candidateIds =
        readOnlyTemplate.execute(
            status -> invoiceRepository.findDebtInvoiceIdsDueOnOrBefore(InvoiceStatus.DEBT, today));

    if (candidateIds == null || candidateIds.isEmpty()) {
      return InvoiceReminderRunResponse.builder()
          .asOfDate(today)
          .candidateCount(0)
          .dueSentCount(0)
          .overdueSentCount(0)
          .skippedDuplicateCount(0)
          .build();
    }

    int dueSentCount = 0;
    int overdueSentCount = 0;
    int skippedDuplicateCount = 0;

    for (UUID invoiceId : candidateIds) {
      try {
        // Each invoice runs in an isolated REQUIRES_NEW sub-transaction so concurrent
        // uq_notifications_dedupe_key races roll back only this item and avoid PostgreSQL 25P02.
        ReminderOutcome outcome =
            requiresNewTemplate.execute(status -> processSingleInvoice(invoiceId, today));
        if (outcome == ReminderOutcome.DUE_SENT) {
          dueSentCount++;
        } else if (outcome == ReminderOutcome.OVERDUE_SENT) {
          overdueSentCount++;
        } else if (outcome == ReminderOutcome.SKIPPED_DUPLICATE) {
          skippedDuplicateCount++;
        }
      } catch (DataIntegrityViolationException dive) {
        if (DataIntegrityViolationClassifier.matchesUniqueConstraint(
            dive, "uq_notifications_dedupe_key")) {
          skippedDuplicateCount++;
          log.debug("Skipped duplicate reminder notification for invoiceId={}", invoiceId);
        } else {
          DataIntegrityViolationClassifier.ViolationInfo info =
              DataIntegrityViolationClassifier.extract(dive);
          log.warn(
              "Failed to emit reminder notification for invoiceId={} sqlState={} constraint={}",
              invoiceId,
              info.sqlState(),
              info.constraintName());
        }
      }
    }

    return InvoiceReminderRunResponse.builder()
        .asOfDate(today)
        .candidateCount(candidateIds.size())
        .dueSentCount(dueSentCount)
        .overdueSentCount(overdueSentCount)
        .skippedDuplicateCount(skippedDuplicateCount)
        .build();
  }

  private ReminderOutcome processSingleInvoice(UUID invoiceId, LocalDate today) {
    Optional<Invoice> opt = invoiceRepository.findByIdWithContractAndTenant(invoiceId);
    if (opt.isEmpty()) {
      return ReminderOutcome.IGNORED;
    }

    Invoice invoice = opt.get();
    if (invoice.getStatus() != InvoiceStatus.DEBT) {
      return ReminderOutcome.IGNORED;
    }
    if (invoice.getContract() == null || invoice.getContract().getTenant() == null) {
      return ReminderOutcome.IGNORED;
    }
    Tenant tenant = invoice.getContract().getTenant();

    if (invoice.getDueOn().equals(today)) {
      String dedupeKey = "INVOICE_DUE:" + invoice.getId() + ":" + invoice.getDueOn();
      String title = "Nhắc nhở hóa đơn đến hạn thanh toán";
      String body =
          "Hóa đơn "
              + invoice.getInvoiceCode()
              + " kỳ "
              + invoice.getBillingPeriod()
              + " số tiền "
              + NotificationServiceImpl.formatCurrency(invoice.getAmount())
              + " VNĐ đến hạn thanh toán hôm nay.";
      boolean created =
          notificationService.createIfAbsent(
              tenant, NotificationEventType.INVOICE_DUE, title, body, dedupeKey);
      return created ? ReminderOutcome.DUE_SENT : ReminderOutcome.SKIPPED_DUPLICATE;
    }

    if (invoice.getDueOn().isBefore(today)) {
      String dedupeKey = "INVOICE_OVERDUE:" + invoice.getId();
      String title = "Cảnh báo hóa đơn quá hạn thanh toán";
      String body =
          "Hóa đơn "
              + invoice.getInvoiceCode()
              + " kỳ "
              + invoice.getBillingPeriod()
              + " số tiền "
              + NotificationServiceImpl.formatCurrency(invoice.getAmount())
              + " VNĐ đã quá hạn thanh toán từ ngày "
              + invoice.getDueOn()
              + ". Vui lòng thanh toán sớm để tránh vi phạm.";
      boolean created =
          notificationService.createIfAbsent(
              tenant, NotificationEventType.INVOICE_OVERDUE, title, body, dedupeKey);
      return created ? ReminderOutcome.OVERDUE_SENT : ReminderOutcome.SKIPPED_DUPLICATE;
    }

    return ReminderOutcome.IGNORED;
  }

  private enum ReminderOutcome {
    IGNORED,
    DUE_SENT,
    OVERDUE_SENT,
    SKIPPED_DUPLICATE
  }
}
