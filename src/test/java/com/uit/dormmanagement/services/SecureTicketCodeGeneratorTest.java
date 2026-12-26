package com.uit.dormmanagement.services;

import static org.assertj.core.api.Assertions.assertThat;

import com.uit.dormmanagement.services.impl.SecureTicketCodeGenerator;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class SecureTicketCodeGeneratorTest {

  private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyMMdd");

  @Test
  @DisplayName("generate: formats with current date prefix and increments sequentially")
  void generate_formatsWithCurrentDateAndIncrementsSequentially() {
    SecureTicketCodeGenerator generator = new SecureTicketCodeGenerator();
    String expectedDate = LocalDate.now().format(DATE_FORMATTER);

    String first = generator.generate();
    String second = generator.generate();

    assertThat(first).isEqualTo("TK-" + expectedDate + "-0001");
    assertThat(second).isEqualTo("TK-" + expectedDate + "-0002");
  }

  @Test
  @DisplayName("generate: wraps sequence back to 0001 after reaching 9999")
  void generate_wrapsBackTo0001After9999() {
    SecureTicketCodeGenerator generator = new SecureTicketCodeGenerator();
    AtomicInteger sequence = (AtomicInteger) ReflectionTestUtils.getField(generator, "sequence");
    assertThat(sequence).isNotNull();
    sequence.set(9999);

    String expectedDate = LocalDate.now().format(DATE_FORMATTER);
    String wrapped = generator.generate();
    String afterWrap = generator.generate();

    assertThat(wrapped).isEqualTo("TK-" + expectedDate + "-0001");
    assertThat(afterWrap).isEqualTo("TK-" + expectedDate + "-0002");
  }
}
