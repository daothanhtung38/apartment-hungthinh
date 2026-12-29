package com.hungthinh.hungthinh.operations;

import static org.junit.jupiter.api.Assertions.*;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import java.math.BigDecimal;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OperationsRulesTest {
  @Test
  void bookingIntervalHasThirtyMinuteAlignmentAndBoundedDuration() {
    var now = LocalDateTime.of(2026, 1, 1, 0, 0);
    assertDoesNotThrow(
        () -> BookingService.validateInterval(now.plusDays(1), now.plusDays(1).plusHours(2), now));
    assertThrows(
        UserMessageException.class,
        () -> BookingService.validateInterval(now.plusMinutes(1), now.plusHours(2), now));
    assertThrows(
        UserMessageException.class,
        () -> BookingService.validateInterval(now, now.plusHours(1), now));
    assertThrows(
        UserMessageException.class,
        () -> BookingService.validateInterval(now.plusDays(1), now.plusDays(1).plusHours(5), now));
    assertThrows(
        UserMessageException.class,
        () ->
            BookingService.validateInterval(now.plusDays(91), now.plusDays(91).plusHours(1), now));
  }

  @Test
  void utilityChargesUseDifferenceAndHalfUpWholeVnd() {
    assertEquals(
        new BigDecimal("28500"),
        UtilityBillingService.charge(
            new BigDecimal("10.5"), new BigDecimal("20"), new BigDecimal("3000")));
    assertThrows(
        UserMessageException.class,
        () -> UtilityBillingService.charge(BigDecimal.TEN, BigDecimal.ONE, BigDecimal.TEN));
  }

  @ParameterizedTest
  @ValueSource(strings = {"<svg>script</svg>", "not an image", "%PDF-1.7abc"})
  void fakePhotosAreRejected(String value) {
    assertThrows(
        UserMessageException.class, () -> FeedbackCollaborationService.imageType(value.getBytes()));
  }

  @Test
  void slaIsExplicit() {
    assertEquals(4, FeedbackCollaborationService.slaHours("URGENT"));
    assertEquals(24, FeedbackCollaborationService.slaHours("HIGH"));
    assertEquals(72, FeedbackCollaborationService.slaHours("NORMAL"));
    assertThrows(UserMessageException.class, () -> FeedbackCollaborationService.slaHours("BAD"));
  }
}
