package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.models.entities.bases.BaseEntity;
import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;
import lombok.*;

public final class BookingModels {
  private BookingModels() {}

  @Entity(name = "Amenity")
  @Table(name = "amenities")
  @Getter
  @Setter
  public static class Amenity extends BaseEntity {
    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 300)
    private String description;

    @Column(nullable = false)
    private boolean active = true;
  }

  @Entity(name = "AmenityBooking")
  @Table(
      name = "amenity_bookings",
      uniqueConstraints =
          @UniqueConstraint(
              name = "uk_booking_request",
              columnNames = {"user_id", "request_key"}))
  @Getter
  @Setter
  public static class Booking extends BaseEntity {
    @Column(name = "amenity_id", nullable = false)
    private UUID amenityId;

    @Column(name = "apartment_id", nullable = false)
    private UUID apartmentId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "request_key", nullable = false, length = 80)
    private String requestKey;

    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private LocalDateTime endsAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false, length = 20)
    private String status = "HELD";
  }

  @Entity(name = "AmenitySlot")
  @Table(
      name = "amenity_slots",
      uniqueConstraints =
          @UniqueConstraint(
              name = "uk_amenity_slot",
              columnNames = {"amenity_id", "starts_at"}))
  @Getter
  @Setter
  public static class Slot extends BaseEntity {
    @Column(name = "amenity_id", nullable = false)
    private UUID amenityId;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;
  }
}
