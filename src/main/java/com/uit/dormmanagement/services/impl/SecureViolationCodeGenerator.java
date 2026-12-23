package com.uit.dormmanagement.services.impl;

import com.uit.dormmanagement.services.ViolationCodeGenerator;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

@Component
public class SecureViolationCodeGenerator implements ViolationCodeGenerator {

  private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyMMdd");
  private final AtomicInteger sequence = new AtomicInteger(0);

  @Override
  public String generate() {
    String datePart = LocalDate.now().format(DATE_FORMATTER);
    int seq = sequence.incrementAndGet();
    if (seq > 9999) {
      sequence.set(1);
      seq = 1;
    }
    return "VP-%s-%04d".formatted(datePart, seq);
  }
}
