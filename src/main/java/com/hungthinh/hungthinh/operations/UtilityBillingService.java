package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.global.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.operations.BillingModels.*;
import com.hungthinh.hungthinh.redis.InvalidateCaches;
import com.hungthinh.hungthinh.repositories.InvoiceRepository;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.io.ByteArrayOutputStream;
import java.math.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UtilityBillingService {
  private final EntityManager em;
  private final AccessPolicy access;
  private final InvoiceRepository invoices;
  private final AuditTrail audit;
  private static final Set<String> TYPES = Set.of("WATER", "ELECTRICITY", "MANAGEMENT", "PARKING");

  public record TariffInput(
      @NotBlank String utilityType,
      @NotNull LocalDate effectiveFrom,
      @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal unitPrice) {}

  public record ReadingInput(
      @NotNull UUID apartmentId,
      @NotNull LocalDate period,
      @NotBlank String utilityType,
      @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 3) BigDecimal previousValue,
      @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 3) BigDecimal currentValue) {}

  public List<Tariff> tariffs() {
    staff();
    return em.createQuery(
            "from UtilityTariff order by effectiveFrom desc,utilityType", Tariff.class)
        .setMaxResults(1000)
        .getResultList();
  }

  @Transactional
  public UUID tariff(TariffInput input) {
    staff();
    type(input.utilityType());
    if (input.effectiveFrom().getDayOfMonth() != 1
        || input.effectiveFrom().getYear() < 2000
        || input.effectiveFrom().getYear() > 9998)
      throw new UserMessageException("Đơn giá có hiệu lực từ ngày đầu tháng");
    var t = new Tariff();
    t.setUtilityType(input.utilityType());
    t.setEffectiveFrom(input.effectiveFrom());
    t.setUnitPrice(input.unitPrice());
    em.persist(t);
    audit.record(
        "tariff.create",
        t.getId(),
        null,
        Map.of(
            "type",
            t.getUtilityType(),
            "price",
            t.getUnitPrice(),
            "effectiveFrom",
            t.getEffectiveFrom()));
    return t.getId();
  }

  public record ReadingView(
      UUID id,
      UUID apartmentId,
      String apartmentNumber,
      LocalDate period,
      String utilityType,
      BigDecimal previousValue,
      BigDecimal currentValue) {}

  public PageResponse<ReadingView> readings(Pageable pageable) {
    staff();
    int size = Math.min(100, pageable.getPageSize());
    var rows =
        em.createQuery(
                "select new"
                    + " com.hungthinh.hungthinh.operations.UtilityBillingService$ReadingView(r.id,r.apartmentId,a.apartmentNumber,r.period,r.utilityType,r.previousValue,r.currentValue)"
                    + " from MeterReading r join Apartment a on a.id=r.apartmentId order by"
                    + " r.period desc,r.id",
                ReadingView.class)
            .setFirstResult(Math.toIntExact(pageable.getOffset()))
            .setMaxResults(size)
            .getResultList();
    return PageResponse.from(
        new PageImpl<>(
            rows,
            PageRequest.of(pageable.getPageNumber(), size),
            em.createQuery("select count(r) from MeterReading r", Long.class).getSingleResult()));
  }

  @Transactional
  public UUID reading(ReadingInput input) {
    staff();
    if (!Set.of("WATER", "ELECTRICITY").contains(input.utilityType()))
      throw new UserMessageException("Chỉ nhập chỉ số điện hoặc nước");
    if (input.period().getDayOfMonth() != 1
        || input.currentValue().compareTo(input.previousValue()) < 0)
      throw new UserMessageException("Chọn ngày đầu kỳ và chỉ số mới không nhỏ hơn chỉ số cũ");
    var a = em.find(Apartment.class, input.apartmentId(), LockModeType.PESSIMISTIC_WRITE);
    if (a == null) throw new UserMessageException("Căn hộ không tồn tại");
    if (invoices
        .findByApartmentIdAndMonthAndYear(
            a.getId(), input.period().getMonthValue(), input.period().getYear())
        .isPresent())
      throw new UserMessageException("Kỳ này đã có hóa đơn, không được thay đổi chỉ số");
    var last =
        em.createQuery(
                "from MeterReading where apartmentId=:id and utilityType=:type order by period"
                    + " desc",
                Reading.class)
            .setParameter("id", a.getId())
            .setParameter("type", input.utilityType())
            .setMaxResults(1)
            .getResultList();
    if (!last.isEmpty()
        && (!input.period().equals(last.getFirst().getPeriod().plusMonths(1))
            || last.getFirst().getCurrentValue().compareTo(input.previousValue()) != 0))
      throw new UserMessageException("Chỉ số phải tiếp nối kỳ gần nhất, không bỏ kỳ hoặc nhập lùi");
    var r = new Reading();
    r.setApartmentId(a.getId());
    r.setUtilityType(input.utilityType());
    r.setPeriod(input.period());
    r.setPreviousValue(input.previousValue());
    r.setCurrentValue(input.currentValue());
    em.persist(r);
    audit.record(
        "meter.create",
        r.getId(),
        null,
        Map.of(
            "apartment",
            a.getId(),
            "type",
            r.getUtilityType(),
            "period",
            r.getPeriod(),
            "previous",
            r.getPreviousValue(),
            "current",
            r.getCurrentValue()));
    return r.getId();
  }

  @Transactional
  @InvalidateCaches({"financial"})
  public UUID generate(UUID apartmentId, LocalDate period) {
    staff();
    return generateInternal(apartmentId, period);
  }

  @Transactional
  @InvalidateCaches({"financial"})
  public UUID scheduledGenerate(UUID apartmentId, LocalDate period) {
    return generateInternal(apartmentId, period);
  }

  private UUID generateInternal(UUID apartmentId, LocalDate period) {
    if (period == null
        || period.getDayOfMonth() != 1
        || period.getYear() < 2000
        || period.getYear() > 9998) throw new UserMessageException("Kỳ hóa đơn không hợp lệ");
    var a = em.find(Apartment.class, apartmentId, LockModeType.PESSIMISTIC_WRITE);
    if (a == null) throw new UserMessageException("Căn hộ không tồn tại");
    var old =
        invoices.findByApartmentIdAndMonthAndYear(
            apartmentId, period.getMonthValue(), period.getYear());
    if (old.isPresent()) return old.get().getId();
    var readings =
        em.createQuery("from MeterReading where apartmentId=:id and period=:period", Reading.class)
            .setParameter("id", apartmentId)
            .setParameter("period", period)
            .getResultList();
    if (readings.size() != 2) throw new UserMessageException("Cần đủ chỉ số điện và nước của kỳ");
    Map<String, BigDecimal> fees = new HashMap<>();
    for (var r : readings)
      fees.put(
          r.getUtilityType(),
          charge(
              r.getPreviousValue(), r.getCurrentValue(), price(r.getUtilityType(), period, true)));
    Invoice invoice = new Invoice();
    invoice.setApartment(a);
    invoice.setInvoiceNumber("AUTO" + UUID.randomUUID().toString().replace("-", ""));
    invoice.setMonth(period.getMonthValue());
    invoice.setYear(period.getYear());
    invoice.setWaterFee(fees.get("WATER"));
    invoice.setElectricityFee(fees.get("ELECTRICITY"));
    invoice.setManagementFee(price("MANAGEMENT", period, false));
    invoice.setParkingFee(price("PARKING", period, false));
    BigDecimal total =
        invoice
            .getWaterFee()
            .add(invoice.getElectricityFee())
            .add(invoice.getManagementFee())
            .add(invoice.getParkingFee());
    if (total.compareTo(new BigDecimal("9999999999999.99")) > 0)
      throw new UserMessageException("Tổng tiền vượt giới hạn");
    invoice.setTotalAmount(total);
    invoice.setDueDate(period.plusMonths(1).withDayOfMonth(10));
    invoice.setStatus(total.signum() == 0 ? InvoiceStatus.PAID : InvoiceStatus.PENDING);
    invoices.saveAndFlush(invoice);
    audit.record(
        "invoice.generate",
        invoice.getId(),
        null,
        Map.of("total", total, "period", period, "apartment", apartmentId));
    return invoice.getId();
  }

  private BigDecimal price(String type, LocalDate period, boolean required) {
    var result =
        em.createQuery(
                "from UtilityTariff where utilityType=:type and effectiveFrom<=:period order by"
                    + " effectiveFrom desc",
                Tariff.class)
            .setParameter("type", type)
            .setParameter("period", period)
            .setMaxResults(1)
            .getResultList();
    if (result.isEmpty()) {
      if (required) throw new UserMessageException("Chưa có đơn giá " + type + " cho kỳ này");
      return BigDecimal.ZERO;
    }
    return result.getFirst().getUnitPrice();
  }

  public static BigDecimal charge(BigDecimal before, BigDecimal after, BigDecimal rate) {
    if (before == null
        || after == null
        || rate == null
        || before.signum() < 0
        || rate.signum() < 0
        || after.compareTo(before) < 0)
      throw new UserMessageException("Chỉ số hoặc đơn giá không hợp lệ");
    return after.subtract(before).multiply(rate).setScale(0, RoundingMode.HALF_UP);
  }

  public byte[] export(UUID invoiceId) {
    var invoice = em.find(Invoice.class, invoiceId);
    if (invoice == null) throw new UserMessageException("Hóa đơn không tồn tại");
    access.apartmentRead(
        invoice.getApartment(), UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
    try (var workbook = new XSSFWorkbook();
        var output = new ByteArrayOutputStream()) {
      var sheet = workbook.createSheet("Hóa đơn");
      String[][] labels = {
        {"Hóa đơn", invoice.getInvoiceNumber()},
        {"Căn hộ", invoice.getApartment().getApartmentNumber()},
        {"Kỳ", invoice.getMonth() + "/" + invoice.getYear()},
        {"Trạng thái", invoice.getStatus().name()}
      };
      int row = 0;
      for (var pair : labels) {
        var r = sheet.createRow(row++);
        r.createCell(0).setCellValue(pair[0]);
        r.createCell(1).setCellValue(pair[1]);
      }
      Map<String, BigDecimal> fees = new LinkedHashMap<>();
      fees.put("Quản lý", invoice.getManagementFee());
      fees.put("Nước", invoice.getWaterFee());
      fees.put("Điện", invoice.getElectricityFee());
      fees.put("Gửi xe", invoice.getParkingFee());
      fees.put("Khác", invoice.getOtherFee());
      fees.put("Tổng lập hóa đơn", invoice.getTotalAmount());
      for (var pair : fees.entrySet()) {
        var r = sheet.createRow(row++);
        r.createCell(0).setCellValue(pair.getKey());
        r.createCell(1).setCellValue(pair.getValue() == null ? 0 : pair.getValue().doubleValue());
      }
      sheet.setColumnWidth(0, 7000);
      sheet.setColumnWidth(1, 9500);
      workbook.write(output);
      return output.toByteArray();
    } catch (java.io.IOException e) {
      throw new IllegalStateException("Không thể xuất hóa đơn", e);
    }
  }

  private void staff() {
    access.requireRoles(UserRole.ADMIN, UserRole.ACCOUNTANT);
  }

  private void type(String type) {
    if (!TYPES.contains(type)) throw new UserMessageException("Loại đơn giá không hợp lệ");
  }
}
