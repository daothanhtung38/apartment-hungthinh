package com.hungthinh.hungthinh.operations;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BookingJobs {
  private final BookingService bookings;

  @Scheduled(fixedDelay = 60000)
  public void expire() {
    bookings.expire();
  }
}
