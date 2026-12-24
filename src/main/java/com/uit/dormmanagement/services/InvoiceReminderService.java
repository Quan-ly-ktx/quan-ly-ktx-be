package com.uit.dormmanagement.services;

import com.uit.dormmanagement.dtos.response.notification.InvoiceReminderRunResponse;

public interface InvoiceReminderService {

  InvoiceReminderRunResponse generateDueAndOverdueReminders();
}
