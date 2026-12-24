package com.uit.dormmanagement.schedulers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.uit.dormmanagement.configs.TimeConfig;
import com.uit.dormmanagement.dtos.response.notification.InvoiceReminderRunResponse;
import com.uit.dormmanagement.services.InvoiceReminderService;
import com.uit.dormmanagement.services.impl.InvoiceReminderServiceImpl;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(MockitoExtension.class)
class InvoiceReminderSchedulerTest {

  @Mock private InvoiceReminderService invoiceReminderService;

  @Test
  @DisplayName(
      "sendDailyInvoiceReminders delegates to InvoiceReminderService and logs summary counts")
  void sendDailyInvoiceReminders_delegatesAndLogsCounts() {
    InvoiceReminderScheduler scheduler = new InvoiceReminderScheduler(invoiceReminderService);
    LocalDate today = LocalDate.of(2026, 11, 5);
    when(invoiceReminderService.generateDueAndOverdueReminders())
        .thenReturn(
            InvoiceReminderRunResponse.builder()
                .asOfDate(today)
                .candidateCount(5)
                .dueSentCount(2)
                .overdueSentCount(2)
                .skippedDuplicateCount(1)
                .build());

    Logger logger = (Logger) LoggerFactory.getLogger(InvoiceReminderScheduler.class);
    Level previousLevel = logger.getLevel();
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    logger.setLevel(Level.INFO);

    try {
      scheduler.sendDailyInvoiceReminders();

      verify(invoiceReminderService).generateDueAndOverdueReminders();
      verifyNoMoreInteractions(invoiceReminderService);

      List<String> loggedMessages =
          appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
      assertThat(loggedMessages)
          .anySatisfy(
              msg ->
                  assertThat(msg)
                      .contains("2026-11-05")
                      .contains("candidates=5")
                      .contains("dueSent=2")
                      .contains("overdueSent=2")
                      .contains("skippedDuplicate=1"));
    } finally {
      logger.detachAppender(appender);
      logger.setLevel(previousLevel);
    }
  }

  @Test
  @DisplayName(
      "sendDailyInvoiceReminders declares 08:00 Asia/Ho_Chi_Minh cron and NO outer @Transactional")
  void sendDailyInvoiceReminders_hasExpectedScheduleAndNoOuterTransactional() throws Exception {
    assertThat(InvoiceReminderScheduler.class.getAnnotation(Transactional.class)).isNull();
    assertThat(InvoiceReminderServiceImpl.class.getAnnotation(Transactional.class)).isNull();

    Method schedulerMethod = InvoiceReminderScheduler.class.getMethod("sendDailyInvoiceReminders");
    Scheduled scheduled = schedulerMethod.getAnnotation(Scheduled.class);
    assertThat(scheduled).isNotNull();
    assertThat(scheduled.cron()).isEqualTo("0 0 8 * * *");
    assertThat(scheduled.zone()).isEqualTo(TimeConfig.DORM_ZONE.getId());
    assertThat(schedulerMethod.getAnnotation(Transactional.class)).isNull();

    Method serviceMethod =
        InvoiceReminderServiceImpl.class.getMethod("generateDueAndOverdueReminders");
    assertThat(serviceMethod.getAnnotation(Transactional.class)).isNull();
  }
}
