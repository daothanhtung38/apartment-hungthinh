package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.redis.InvalidateCaches;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.PaymentMapper;
import com.hungthinh.hungthinh.models.dtos.invoice.InvoicePaymentRequest;
import com.hungthinh.hungthinh.models.dtos.payment.*;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.repositories.*;
import com.hungthinh.hungthinh.services.interfaces.IPaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class PaymentService implements IPaymentService {
    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final ApartmentRepository apartments;
    private final PaymentMapper paymentMapper;
    private final AccessPolicy access;
    private final Clock deviceClock;
    @Value("${app.vietqr.enabled:false}") private boolean qrEnabled;
    @Value("${app.vietqr.bank-bin:}") private String bankBin;
    @Value("${app.vietqr.account-number:}") private String accountNumber;
    @Value("${app.vietqr.account-name:}") private String accountName;

    @Override @Transactional
    @InvalidateCaches({"financial"})
    public ApiResult<String> processInvoicePayment(String number, InvoicePaymentRequest request) {
        User cashier = access.requireRoles(UserRole.ADMIN, UserRole.ACCOUNTANT);
        Invoice invoice = invoiceRepository.lockByInvoiceNumber(number).orElseThrow(() -> new UserMessageException("Hóa đơn không tồn tại"));
        requirePayable(invoice);
        BigDecimal amount = InvoiceService.money(request.getAmount());
        if (amount.signum() <= 0) throw new UserMessageException("Số tiền thanh toán phải lớn hơn 0");
        BigDecimal alreadyPaid = paymentRepository.totalPaid(invoice.getId());
        BigDecimal outstanding = invoice.getTotalAmount().subtract(alreadyPaid);
        if (amount.compareTo(outstanding) > 0) throw new UserMessageException("Số tiền thanh toán vượt số dư còn phải trả");
        PaymentMethod method;
        try { method = PaymentMethod.valueOf(request.getPaymentMethod().trim().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException | NullPointerException exception) { throw new UserMessageException("Phương thức thanh toán không hợp lệ"); }
        String transaction = trim(request.getTransactionId());
        if (transaction != null && transaction.toUpperCase(Locale.ROOT).startsWith("SEPAY:"))
            throw new UserMessageException("Tiền tố SEPAY: dành riêng cho khoản thu tự động từ SePay");
        if (transaction != null && transaction.length() > 100 || request.getNotes() != null && request.getNotes().length() > 500)
            throw new UserMessageException("Mã giao dịch tối đa 100 ký tự; ghi chú tối đa 500 ký tự");
        if (method != PaymentMethod.CASH && transaction == null) throw new UserMessageException("Cần mã giao dịch ngân hàng/ví để xác nhận khoản thu");
        if (transaction != null && paymentRepository.existsByTransactionId(transaction)) throw new UserMessageException("Mã giao dịch đã tồn tại");
        Payment payment = new Payment();
        payment.setInvoice(invoice);
        payment.setPaymentCode("TT" + UUID.randomUUID().toString().replace("-", ""));
        payment.setPaymentDate(LocalDateTime.now(deviceClock));
        payment.setAmount(amount);
        payment.setPaymentMethod(method);
        payment.setTransactionId(transaction);
        payment.setNotes(trim(request.getNotes()));
        payment.setReceivedBy(cashier);
        paymentRepository.saveAndFlush(payment);
        BigDecimal paid = alreadyPaid.add(amount);
        invoice.setStatus(paid.compareTo(invoice.getTotalAmount()) >= 0 ? InvoiceStatus.PAID
                : invoice.getDueDate() != null && invoice.getDueDate().isBefore(LocalDate.now(deviceClock)) ? InvoiceStatus.OVERDUE : InvoiceStatus.PENDING);
        invoiceRepository.saveAndFlush(invoice);
        return ApiResult.success(null, "Đã ghi nhận khoản thu cho hóa đơn " + number);
    }

    @Override
    public ApiResult<List<PaymentGetsResponse>> getPaymentsByApartment(String number) {
        Apartment home = apartments.findByApartmentNumber(number).orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
        access.apartmentRead(home, UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
        return ApiResult.success(paymentRepository.findByInvoiceApartmentApartmentNumber(number).stream().map(paymentMapper::toResponse).toList(), "Lấy lịch sử thanh toán thành công");
    }
    @Override
    public ApiResult<List<PaymentGetsResponse>> getPaymentByInvoice(String number) {
        Invoice invoice = invoiceRepository.findByInvoiceNumber(number).orElseThrow(() -> new UserMessageException("Hóa đơn không tồn tại"));
        access.apartmentRead(invoice.getApartment(), UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
        return ApiResult.success(paymentRepository.findByInvoiceId(invoice.getId()).stream().map(paymentMapper::toResponse).toList(), "Lấy lịch sử thanh toán thành công");
    }
    @Override
    public ApiResult<PaymentGetsResponse> getPaymentByCode(String code) {
        Payment payment = paymentRepository.findByPaymentCode(code).orElseThrow(() -> new UserMessageException("Thanh toán không tồn tại"));
        access.apartmentRead(payment.getInvoice().getApartment(), UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
        return ApiResult.success(paymentMapper.toResponse(payment), "Lấy thông tin thanh toán thành công");
    }

    @Override @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ApiResult<VietQrResponse> getVietQr(String number, BigDecimal requestedAmount) {
        Invoice invoice = invoiceRepository.findByInvoiceNumber(number).orElseThrow(() -> new UserMessageException("Hóa đơn không tồn tại"));
        access.apartmentRead(invoice.getApartment(), UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
        requirePayable(invoice);
        if (!qrEnabled) throw new UserMessageException("VietQR chưa được cấu hình");
        if (!bankBin.matches("[0-9]{6}") || !accountNumber.matches("[0-9]{6,19}") || accountName.isBlank() || accountName.length() > 100)
            throw new UserMessageException("Cấu hình tài khoản VietQR không hợp lệ");
        BigDecimal remaining = invoice.getTotalAmount().subtract(paymentRepository.totalPaid(invoice.getId()));
        BigDecimal amount = requestedAmount == null ? remaining : InvoiceService.money(requestedAmount);
        if (amount.signum() <= 0 || amount.compareTo(remaining) > 0 || amount.stripTrailingZeros().scale() > 0)
            throw new UserMessageException("VietQR nhận số tiền VND nguyên dương, không vượt số dư hóa đơn");
        String memo = "HD" + invoice.getId().toString().replace("-", "");
        String url = "https://img.vietqr.io/image/" + bankBin + "-" + accountNumber + "-compact2.svg?amount="
                + amount.toBigIntegerExact() + "&addInfo=" + encode(memo) + "&accountName=" + encode(accountName);
        return ApiResult.success(new VietQrResponse(number, bankBin, accountNumber, accountName, amount, memo, url),
                "Thông tin chuyển khoản; chỉ ghi nhận thanh toán sau khi kế toán xác nhận tiền thực nhận");
    }
    private void requirePayable(Invoice invoice) {
        if (invoice.getStatus() == InvoiceStatus.CANCELLED || invoice.getStatus() == InvoiceStatus.PAID)
            throw new UserMessageException("Hóa đơn đã hủy hoặc đã thanh toán đủ");
    }
    private String trim(String text) { return text == null || text.isBlank() ? null : text.trim(); }
    private String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
}
