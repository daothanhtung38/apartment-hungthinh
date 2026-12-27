package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.redis.InvalidateCaches;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.PaymentMapper;
import com.hungthinh.hungthinh.models.dtos.invoice.*;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.global.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.repositories.*;
import com.hungthinh.hungthinh.services.interfaces.IInvoiceService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class InvoiceService implements IInvoiceService {
    private final InvoiceRepository invoiceRepository;
    private final ApartmentRepository apartmentRepository;
    private final PaymentRepository payments;
    private final PaymentMapper paymentMapper;
    private final AccessPolicy access;
    private final Clock deviceClock;

    @Override @Transactional
    @InvalidateCaches({"financial"})
    public ApiResult<UUID> createInvoice(InvoiceCreateRequest request) {
        access.requireRoles(UserRole.ADMIN, UserRole.ACCOUNTANT);
        if (request.getMonth() == null || request.getYear() == null) throw new UserMessageException("Vui lòng chọn tháng/năm");
        validatePeriod(request.getMonth(), request.getYear());
        Apartment home = apartmentRepository.findByApartmentNumber(request.getApartmentNumber())
                .orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
        requireNewPeriod(home, request.getMonth(), request.getYear());
        Invoice invoice = build(home, request.getMonth(), request.getYear(), request.getDueDate(),
                request.getManagementFee(), request.getWaterFee(), request.getElectricityFee(), request.getParkingFee(), request.getOtherFee());
        invoiceRepository.saveAndFlush(invoice);
        return ApiResult.success(invoice.getId(), "Tạo hóa đơn thành công");
    }

    @Override @Transactional
    @InvalidateCaches({"financial"})
    public ApiResult<String> createBulkInvoice(InvoiceBulkCreateRequest request) {
        access.requireRoles(UserRole.ADMIN, UserRole.ACCOUNTANT);
        if (request.getMonth() == null || request.getYear() == null) throw new UserMessageException("Vui lòng chọn tháng/năm");
        validatePeriod(request.getMonth(), request.getYear());
        int created = 0, skipped = 0, page = 0;
        Page<Apartment> batch;
        do {
            batch = apartmentRepository.findAll(PageRequest.of(page++, 100, Sort.by("id")));
            for (Apartment home : batch) {
                if (invoiceRepository.findByApartmentIdAndMonthAndYear(home.getId(), request.getMonth(), request.getYear()).isPresent()) {
                    skipped++;
                    continue;
                }
                invoiceRepository.save(build(home, request.getMonth(), request.getYear(), request.getDueDate(),
                        request.getManagementFee(), request.getWaterFee(), request.getElectricityFee(), request.getParkingFee(), request.getOtherFee()));
                created++;
            }
            invoiceRepository.flush();
        } while (batch.hasNext());
        return ApiResult.success(null, "Đã tạo " + created + " hóa đơn; bỏ qua " + skipped + " hóa đơn đã tồn tại");
    }

    @Override @Transactional
    @InvalidateCaches({"financial"})
    public ApiResult<String> updateInvoice(UUID id, InvoiceUpdateRequest request) {
        access.requireRoles(UserRole.ADMIN, UserRole.ACCOUNTANT);
        Invoice invoice = locked(id);
        if (invoice.getStatus() == InvoiceStatus.CANCELLED || invoice.getStatus() == InvoiceStatus.PAID || payments.existsByInvoiceId(id)) {
            throw new UserMessageException("Không sửa hóa đơn đã hủy, đã thanh toán hoặc đã có khoản thu");
        }
        if (request.getStatus() != null) throw new UserMessageException("Dùng API hủy riêng; trạng thái thanh toán do hệ thống tính");
        if (request.getManagementFee() != null) invoice.setManagementFee(money(request.getManagementFee()));
        if (request.getWaterFee() != null) invoice.setWaterFee(money(request.getWaterFee()));
        if (request.getElectricityFee() != null) invoice.setElectricityFee(money(request.getElectricityFee()));
        if (request.getParkingFee() != null) invoice.setParkingFee(money(request.getParkingFee()));
        if (request.getOtherFee() != null) invoice.setOtherFee(money(request.getOtherFee()));
        if (request.getDueDate() != null) invoice.setDueDate(request.getDueDate());
        invoice.setTotalAmount(total(invoice));
        invoice.setStatus(unpaidStatus(invoice));
        invoiceRepository.saveAndFlush(invoice);
        return ApiResult.success(null, "Cập nhật hóa đơn thành công");
    }

    @Override @Transactional
    @InvalidateCaches({"financial"})
    public ApiResult<String> cancelInvoice(UUID id) {
        access.requireRoles(UserRole.ADMIN, UserRole.ACCOUNTANT);
        Invoice invoice = locked(id);
        if (invoice.getStatus() == InvoiceStatus.CANCELLED) return ApiResult.success(null, "Hóa đơn đã hủy");
        if (invoice.getStatus() == InvoiceStatus.PAID || payments.existsByInvoiceId(id)) {
            throw new UserMessageException("Không hủy hóa đơn đã có khoản thu; cần xử lý hoàn tiền/đối soát riêng");
        }
        invoice.setStatus(InvoiceStatus.CANCELLED);
        invoiceRepository.saveAndFlush(invoice);
        return ApiResult.success(null, "Hủy hóa đơn thành công");
    }

    @Override
    public ApiResult<InvoiceDetailResponse> getInvoice(UUID id) {
        Invoice invoice = invoiceRepository.findById(id).orElseThrow(() -> new UserMessageException("Hóa đơn không tồn tại"));
        access.apartmentRead(invoice.getApartment(), UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
        var receipts = payments.findByInvoiceId(id).stream().map(paymentMapper::toResponse).toList();
        BigDecimal paid = receipts.stream().map(p -> p.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal outstanding = invoice.getStatus() == InvoiceStatus.CANCELLED ? BigDecimal.ZERO : invoice.getTotalAmount().subtract(paid).max(BigDecimal.ZERO);
        return ApiResult.success(new InvoiceDetailResponse(mapToInvoiceResponse(invoice), invoice.getStatus(), paid, outstanding, receipts), "Lấy chi tiết hóa đơn thành công");
    }

    @Override
    public ApiResult<PageResponse<InvoiceGetsResponse>> searchInvoices(String q, String status, Integer month, Integer year, UUID apartmentId, Pageable pageable) {
        User actor = access.requireRoles(UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT, UserRole.RESIDENT);
        validatePeriod(month, year);
        if (apartmentId != null) {
            Apartment apartment = apartmentRepository.findById(apartmentId).orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
            access.apartmentRead(apartment, UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
        }
        InvoiceStatus filter = status == null || status.isBlank() ? null : parseStatus(status);
        String keyword = QuerySupport.text(q);
        Specification<Invoice> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (actor.getRole() == UserRole.RESIDENT) predicates.add(QuerySupport.membership(root.get("apartment"), query, cb, actor.getId()));
            if (apartmentId != null) predicates.add(cb.equal(root.get("apartment").get("id"), apartmentId));
            if (filter != null) predicates.add(cb.equal(root.get("status"), filter));
            if (month != null) predicates.add(cb.equal(root.get("month"), month));
            if (year != null) predicates.add(cb.equal(root.get("year"), year));
            if (keyword != null) predicates.add(cb.or(cb.like(cb.lower(root.get("invoiceNumber")), keyword, '!'),
                    cb.like(cb.lower(root.get("apartment").get("apartmentNumber")), keyword, '!')));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        var page = invoiceRepository.findAll(specification, QuerySupport.page(pageable,
                "id", "invoiceNumber", "month", "year", "totalAmount", "dueDate", "status", "createTime", "lastModifiedTime"));
        return ApiResult.success(PageResponse.from(page.map(this::mapToInvoiceResponse)), "Lấy danh sách hóa đơn thành công");
    }

    @Override
    public ApiResult<List<InvoiceGetsResponse>> getInvoiceWithFilter(String status, Integer month, Integer year) {
        var page = searchInvoices(null, status, month, year, null, PageRequest.of(0, 100));
        return ApiResult.success(page.getData().content(), page.getUserMessage());
    }

    @Override
    public ApiResult<List<InvoiceGetsResponse>> getInvoiceByApartment(String number) {
        Apartment home = apartmentRepository.findByApartmentNumber(number).orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
        access.apartmentRead(home, UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
        var page = searchInvoices(null, null, null, null, home.getId(), PageRequest.of(0, 100));
        return ApiResult.success(page.getData().content(), page.getUserMessage());
    }

    private Invoice build(Apartment home, int month, int year, LocalDate due, BigDecimal management, BigDecimal water, BigDecimal electricity, BigDecimal parking, BigDecimal other) {
        Invoice invoice = new Invoice();
        invoice.setApartment(home); invoice.setMonth(month); invoice.setYear(year);
        invoice.setInvoiceNumber(String.format("HD%s%02d%d", home.getApartmentNumber(), month, year));
        invoice.setManagementFee(money(management)); invoice.setWaterFee(money(water)); invoice.setElectricityFee(money(electricity));
        invoice.setParkingFee(money(parking)); invoice.setOtherFee(money(other));
        invoice.setTotalAmount(total(invoice));
        invoice.setDueDate(due == null ? LocalDate.now(deviceClock).plusDays(30) : due);
        invoice.setStatus(unpaidStatus(invoice));
        return invoice;
    }
    private InvoiceStatus unpaidStatus(Invoice invoice) {
        return invoice.getTotalAmount().signum() == 0 ? InvoiceStatus.PAID
                : invoice.getDueDate() != null && invoice.getDueDate().isBefore(LocalDate.now(deviceClock)) ? InvoiceStatus.OVERDUE : InvoiceStatus.PENDING;
    }
    private BigDecimal total(Invoice invoice) {
        return money(money(invoice.getManagementFee()).add(money(invoice.getWaterFee())).add(money(invoice.getElectricityFee()))
                .add(money(invoice.getParkingFee())).add(money(invoice.getOtherFee())));
    }
    public static BigDecimal money(BigDecimal amount) {
        if (amount == null) return BigDecimal.ZERO;
        if (amount.signum() < 0 || amount.stripTrailingZeros().scale() > 2 || amount.compareTo(new BigDecimal("9999999999999.99")) > 0)
            throw new UserMessageException("Số tiền phải không âm, tối đa 13 chữ số phần nguyên và 2 chữ số thập phân");
        return amount;
    }
    private void validatePeriod(Integer month, Integer year) {
        if (month != null && (month < 1 || month > 12) || year != null && (year < 1900 || year > 9999))
            throw new UserMessageException("Tháng/năm không hợp lệ");
    }
    private void requireNewPeriod(Apartment home, int month, int year) {
        if (invoiceRepository.findByApartmentIdAndMonthAndYear(home.getId(), month, year).isPresent())
            throw new UserMessageException("Căn hộ đã có hóa đơn cho tháng/năm này");
    }
    private Invoice locked(UUID id) { return invoiceRepository.lockById(id).orElseThrow(() -> new UserMessageException("Hóa đơn không tồn tại")); }
    private InvoiceStatus parseStatus(String value) {
        try { return InvoiceStatus.valueOf(value.trim().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException exception) { throw new UserMessageException("Trạng thái hóa đơn không hợp lệ"); }
    }
    private InvoiceGetsResponse mapToInvoiceResponse(Invoice i) {
        return new InvoiceGetsResponse(i.getId(), i.getInvoiceNumber(), i.getApartment().getApartmentNumber(),
                i.getApartment().getOwner() == null ? "" : i.getApartment().getOwner().getUsername(), i.getMonth(), i.getYear(),
                i.getManagementFee(), i.getWaterFee(), i.getElectricityFee(), i.getParkingFee(), i.getOtherFee(),
                i.getTotalAmount(), i.getDueDate(), i.getStatus().getDisplayName());
    }
}
