package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.models.entities.bases.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import lombok.*;

public final class BillingModels {
  private BillingModels() {}

  @Entity(name = "UtilityTariff")
  @Table(
      name = "utility_tariffs",
      uniqueConstraints = @UniqueConstraint(columnNames = {"utility_type", "effective_from"}))
  @Getter
  @Setter
  public static class Tariff extends BaseEntity {
    @Column(name = "utility_type", nullable = false, length = 20)
    private String utilityType;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "unit_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal unitPrice;
  }

  @Entity(name = "MeterReading")
  @Table(
      name = "meter_readings",
      uniqueConstraints =
          @UniqueConstraint(
              name = "uk_meter_period",
              columnNames = {"apartment_id", "period", "utility_type"}))
  @Getter
  @Setter
  public static class Reading extends BaseEntity {
    @Column(name = "apartment_id", nullable = false)
    private UUID apartmentId;

    @Column(nullable = false)
    private LocalDate period;

    @Column(name = "utility_type", nullable = false, length = 20)
    private String utilityType;

    @Column(name = "previous_value", nullable = false, precision = 15, scale = 3)
    private BigDecimal previousValue;

    @Column(name = "current_value", nullable = false, precision = 15, scale = 3)
    private BigDecimal currentValue;
  }
}
