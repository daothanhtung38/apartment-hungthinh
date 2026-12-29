package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.global.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.operations.BookingModels.*;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookingService {
  private final EntityManager em;
  private final AccessPolicy access;
  private final AuditTrail audit;
  private final Clock deviceClock;

  public record AmenityInput(
      @NotBlank @Size(max = 100) String name, @Size(max = 300) String description) {}

  public record HoldInput(
      @NotNull UUID amenityId,
      @NotNull UUID apartmentId,
      @NotNull LocalDateTime startsAt,
      @NotNull LocalDateTime endsAt,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record BookingView(
      UUID id,
      UUID amenityId,
      String amenityName,
      UUID apartmentId,
      String apartmentNumber,
      String bookedBy,
      LocalDateTime startsAt,
      LocalDateTime endsAt,
      LocalDateTime expiresAt,
      String status) {}

  public List<Amenity> amenities() {
    access.currentUser();
    return em.createQuery("from Amenity order by name", Amenity.class)
        .setMaxResults(1000)
        .getResultList();
  }

  @Transactional
  public UUID createAmenity(AmenityInput input) {
    access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
    var a = new Amenity();
    a.setName(input.name().trim());
    a.setDescription(input.description());
    em.persist(a);
    audit.record("amenity.create", a.getId(), null, Map.of("name", a.getName()));
    return a.getId();
  }

  @Transactional
  public void active(UUID id, boolean active) {
    access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
    var a = em.find(Amenity.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (a == null) throw new UserMessageException("Tiện ích không tồn tại");
    a.setActive(active);
    audit.record("amenity.active", id, null, Map.of("active", active));
  }

  public PageResponse<BookingView> bookings(Pageable pageable) {
    var actor = access.requireRoles(UserRole.ADMIN, UserRole.MANAGER, UserRole.RESIDENT);
    String where = actor.getRole() == UserRole.RESIDENT ? " where b.userId=:user" : "";
    var query =
        em.createQuery(
            "select new"
                + " com.hungthinh.hungthinh.operations.BookingService$BookingView(b.id,b.amenityId,a.name,b.apartmentId,h.apartmentNumber,u.username,b.startsAt,b.endsAt,b.expiresAt,b.status)"
                + " from AmenityBooking b join Amenity a on a.id=b.amenityId join Apartment h on"
                + " h.id=b.apartmentId join User u on u.id=b.userId"
                + where
                + " order by b.startsAt desc,b.id",
            BookingView.class);
    var count = em.createQuery("select count(b) from AmenityBooking b" + where, Long.class);
    if (!where.isEmpty()) {
      query.setParameter("user", actor.getId());
      count.setParameter("user", actor.getId());
    }
    var page = PageRequest.of(pageable.getPageNumber(), Math.min(100, pageable.getPageSize()));
    return PageResponse.from(
        new PageImpl<>(
            query
                .setFirstResult(Math.toIntExact(page.getOffset()))
                .setMaxResults(page.getPageSize())
                .getResultList(),
            page,
            count.getSingleResult()));
  }

  @Transactional(timeout = 15)
  public BookingView hold(HoldInput input) {
    var actor = access.requireRoles(UserRole.RESIDENT);
    LocalDateTime now = now();
    validateInterval(input.startsAt(), input.endsAt(), now);
    var home = em.find(Apartment.class, input.apartmentId());
    if (home == null) throw new UserMessageException("Căn hộ không tồn tại");
    access.apartmentRead(home);
    var amenity = em.find(Amenity.class, input.amenityId(), LockModeType.PESSIMISTIC_WRITE);
    if (amenity == null || !amenity.isActive())
      throw new UserMessageException("Tiện ích không khả dụng");
    var existing =
        em.createQuery("from AmenityBooking where userId=:user and requestKey=:key", Booking.class)
            .setParameter("user", actor.getId())
            .setParameter("key", input.requestKey())
            .getResultList();
    if (!existing.isEmpty()) {
      var b = existing.getFirst();
      if (!b.getAmenityId().equals(input.amenityId())
          || !b.getApartmentId().equals(input.apartmentId())
          || !b.getStartsAt().equals(input.startsAt())
          || !b.getEndsAt().equals(input.endsAt()))
        throw new UserMessageException("Mã yêu cầu đã dùng cho lựa chọn khác");
      return view(b);
    }
    expireFor(amenity.getId(), now);
    long occupied =
        em.createQuery(
                "select count(s) from AmenitySlot s where amenityId=:id and startsAt>=:from and"
                    + " startsAt<:until",
                Long.class)
            .setParameter("id", amenity.getId())
            .setParameter("from", input.startsAt())
            .setParameter("until", input.endsAt())
            .getSingleResult();
    if (occupied > 0)
      throw new UserMessageException(
          "Khung giờ đã được giữ hoặc đã đặt. Vui lòng chọn thời gian khác.");
    var booking = new Booking();
    booking.setAmenityId(amenity.getId());
    booking.setApartmentId(home.getId());
    booking.setUserId(actor.getId());
    booking.setRequestKey(input.requestKey());
    booking.setStartsAt(input.startsAt());
    booking.setEndsAt(input.endsAt());
    booking.setExpiresAt(now.plusMinutes(5));
    em.persist(booking);
    for (var slot = input.startsAt(); slot.isBefore(input.endsAt()); slot = slot.plusMinutes(30)) {
      var s = new Slot();
      s.setAmenityId(amenity.getId());
      s.setBookingId(booking.getId());
      s.setStartsAt(slot);
      em.persist(s);
    }
    em.flush();
    audit.record(
        "booking.hold",
        booking.getId(),
        null,
        Map.of("amenity", amenity.getId(), "startsAt", booking.getStartsAt()));
    return view(booking);
  }

  @Transactional(timeout = 15)
  public BookingView transition(UUID id, boolean confirm) {
    var actor = access.requireRoles(UserRole.RESIDENT, UserRole.ADMIN, UserRole.MANAGER);
    var initial = em.find(Booking.class, id);
    if (initial == null) throw new UserMessageException("Đặt chỗ không tồn tại");
    if (!initial.getUserId().equals(actor.getId())
        && (confirm || actor.getRole() == UserRole.RESIDENT))
      throw new AccessDeniedException("Không có quyền xử lý đặt chỗ");
    em.find(Amenity.class, initial.getAmenityId(), LockModeType.PESSIMISTIC_WRITE);
    var b = em.find(Booking.class, id, LockModeType.PESSIMISTIC_WRITE);
    em.refresh(b);
    if (confirm) {
      if ("CONFIRMED".equals(b.getStatus())) return view(b);
      if (!"HELD".equals(b.getStatus()) || !b.getExpiresAt().isAfter(now()))
        throw new UserMessageException("Lượt giữ đã hết hạn hoặc bị hủy");
      b.setStatus("CONFIRMED");
    } else {
      if ("CANCELLED".equals(b.getStatus()) || "EXPIRED".equals(b.getStatus())) return view(b);
      if (!b.getStartsAt().isAfter(now()))
        throw new UserMessageException("Không thể hủy lịch đã bắt đầu");
      release(b, "CANCELLED");
    }
    audit.record(
        confirm ? "booking.confirm" : "booking.cancel", id, null, Map.of("status", b.getStatus()));
    return view(b);
  }

  @Transactional
  public void expire() {
    for (UUID id :
        em.createQuery(
                "select distinct amenityId from AmenityBooking where status='HELD' and"
                    + " expiresAt<=:now order by amenityId",
                UUID.class)
            .setParameter("now", now())
            .setMaxResults(1000)
            .getResultList()) {
      em.find(Amenity.class, id, LockModeType.PESSIMISTIC_WRITE);
      expireFor(id, now());
    }
  }

  private void expireFor(UUID amenity, LocalDateTime now) {
    for (var b :
        em.createQuery(
                "from AmenityBooking where amenityId=:id and status='HELD' and expiresAt<=:now",
                Booking.class)
            .setParameter("id", amenity)
            .setParameter("now", now)
            .getResultList()) release(b, "EXPIRED");
    em.flush();
  }

  private void release(Booking b, String status) {
    em.createQuery("delete from AmenitySlot where bookingId=:id")
        .setParameter("id", b.getId())
        .executeUpdate();
    b.setStatus(status);
  }

  private BookingView view(Booking b) {
    return new BookingView(
        b.getId(),
        b.getAmenityId(),
        em.find(Amenity.class, b.getAmenityId()).getName(),
        b.getApartmentId(),
        em.find(Apartment.class, b.getApartmentId()).getApartmentNumber(),
        em.find(com.hungthinh.hungthinh.models.entities.bases.User.class, b.getUserId())
            .getUsername(),
        b.getStartsAt(),
        b.getEndsAt(),
        b.getExpiresAt(),
        b.getStatus());
  }

  private LocalDateTime now() {
    return LocalDateTime.now(deviceClock);
  }

  public static void validateInterval(LocalDateTime start, LocalDateTime end, LocalDateTime now) {
    if (start == null
        || end == null
        || !start.isAfter(now)
        || start.isAfter(now.plusDays(90))
        || !end.isAfter(start)
        || end.isAfter(start.plusHours(4))
        || start.getMinute() % 30 != 0
        || end.getMinute() % 30 != 0
        || start.getSecond() != 0
        || end.getSecond() != 0
        || start.getNano() != 0
        || end.getNano() != 0)
      throw new UserMessageException("Chọn khung 30 phút trong 90 ngày tới, tối đa 4 giờ");
  }
}
