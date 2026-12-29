package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.repositories.ApartmentRepository;
import java.time.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.billing.scheduled-enabled", havingValue = "true")
public class BillingJobs {
  private final ApartmentRepository apartments;
  private final UtilityBillingService billing;
  private final Clock deviceClock;

  @Scheduled(cron = "${app.billing.cron:0 0 6 1 * *}", zone = "Asia/Ho_Chi_Minh")
  public void generate() {
    var period = LocalDate.now(deviceClock).minusMonths(1).withDayOfMonth(1);
    int page = 0;
    org.springframework.data.domain.Page<com.hungthinh.hungthinh.models.entities.bases.Apartment>
        batch;
    do {
      batch = apartments.findAll(PageRequest.of(page++, 100));
      for (var a : batch)
        try {
          billing.scheduledGenerate(a.getId(), period);
        } catch (RuntimeException e) {
          org.slf4j.LoggerFactory.getLogger(getClass())
              .warn(
                  "Billing skipped apartment={} period={} reason={}",
                  a.getId(),
                  period,
                  e.getMessage());
        }
    } while (batch.hasNext());
  }
}
