package com.uit.dormmanagement.schedulers;

import com.uit.dormmanagement.dtos.response.notification.InvoiceReminderRunResponse;
import com.uit.dormmanagement.services.InvoiceReminderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class InvoiceReminderScheduler {

  private final InvoiceReminderService invoiceReminderService;

  @Scheduled(cron = "0 0 8 * * *", zone = "Asia/Ho_Chi_Minh")
  public void sendDailyInvoiceReminders() {
    InvoiceReminderRunResponse result = invoiceReminderService.generateDueAndOverdueReminders();
    log.info(
        "InvoiceReminderScheduler completed for asOfDate={}: candidates={}, dueSent={}, overdueSent={}, skippedDuplicate={}",
        result.asOfDate(),
        result.candidateCount(),
        result.dueSentCount(),
        result.overdueSentCount(),
        result.skippedDuplicateCount());
  }
}
