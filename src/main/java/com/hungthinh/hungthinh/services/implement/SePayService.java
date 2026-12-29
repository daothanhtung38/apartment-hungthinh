package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.configunation.SePayProperties;
import com.hungthinh.hungthinh.models.dtos.payment.*;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.models.global.PageResponse;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.redis.InvalidateCaches;
import com.hungthinh.hungthinh.repositories.*;
import com.hungthinh.hungthinh.services.interfaces.ISePayService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SePayService implements ISePayService {
    private static final Pattern CODE = Pattern.compile("HT[0-9]{16}(?![0-9])", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter BANK_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT);
    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final SePayWebhookEventRepository events;
    private final AccessPolicy access;
    private final SePayProperties properties;
    private final Clock deviceClock;
    private final SecureRandom random = new SecureRandom();

    @Override
    @Transactional
    public ApiResult<SePayQrResponse> createQr(String number, SePayQrRequest request) {
        Invoice invoice = invoices.lockByInvoiceNumber(number)
                .orElseThrow(() -> new UserMessageException("Hóa đơn không tồn tại"));
        access.apartmentRead(invoice.getApartment(), UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
        properties.requireEnabled();
        if (invoice.getStatus() == InvoiceStatus.CANCELLED || invoice.getStatus() == InvoiceStatus.PAID)
            throw new UserMessageException("Hóa đơn đã hủy hoặc đã thanh toán đủ");
        BigDecimal remaining = invoice.getTotalAmount().subtract(payments.totalPaid(invoice.getId()));
        BigDecimal amount = request == null || request.amount() == null ? remaining : request.amount();
        if (!validVnd(amount) || amount.compareTo(remaining) > 0)
            throw new UserMessageException("Số tiền SePay phải là VND nguyên dương và không vượt dư nợ hóa đơn");
        if (invoice.getSepayPaymentCode() == null) {
            String code;
            do { code = "HT" + random.nextLong(1_000_000_000_000_000L, 10_000_000_000_000_000L); }
            while (invoices.existsBySepayPaymentCode(code));
            invoice.setSepayPaymentCode(code);
            invoices.saveAndFlush(invoice);
        }
        String memo = invoice.getSepayPaymentCode();
        String image = "https://vietqr.app/img?acc=" + encode(properties.getAccountNumber())
                + "&bank=" + encode(properties.getBankCode()) + "&amount=" + amount.toBigIntegerExact()
                + "&des=" + encode(memo);
        return ApiResult.success(new SePayQrResponse("SEPAY", number, properties.getBankCode(),
                properties.getAccountNumber(), properties.getAccountName(), amount, memo, image), "Đã tạo mã thanh toán SePay");
    }

    @Override
    @Transactional(timeout = 20)
    @InvalidateCaches({"financial"})
    public void receive(SePayWebhookRequest request) {
        properties.requireEnabled();
        // SePay dashboard's send-test button uses id=0; acknowledge without touching financial data.
        if (request.id() == 0) return;
        SePayWebhookEvent candidate = new SePayWebhookEvent();
        candidate.setId(UUID.randomUUID());
        candidate.setProviderTransactionId(request.id());
        candidate.setBankGateway(request.gateway());
        candidate.setAccountNumber(request.accountNumber());
        candidate.setSubAccount(request.subAccount());
        candidate.setTransferType(request.transferType());
        candidate.setTransferAmount(request.transferAmount());
        candidate.setTransferContent(request.content());
        candidate.setReferenceCode(request.referenceCode());
        if (events.claim(candidate) == 0) return;
        SePayWebhookEvent event = events.findByProviderTransactionId(request.id()).orElseThrow();
        if (!"in".equals(request.transferType())) {
            finish(event, SePayEventStatus.IGNORED, "Giao dịch tiền ra"); return;
        }
        if (!properties.getBankGateway().equalsIgnoreCase(request.gateway().trim())
                || !properties.getAccountNumber().equals(request.accountNumber().trim())
                || blankToNull(request.subAccount()) != null) {
            finish(event, SePayEventStatus.REVIEW, "Ngân hàng hoặc tài khoản nhận không khớp cấu hình"); return;
        }
        Set<String> codes = new LinkedHashSet<>();
        for (String text : List.of(Objects.toString(request.code(), ""), Objects.toString(request.content(), ""))) {
            var matcher = CODE.matcher(text);
            while (matcher.find()) codes.add(matcher.group().toUpperCase(Locale.ROOT));
        }
        if (codes.size() != 1) {
            finish(event, codes.isEmpty() ? SePayEventStatus.IGNORED : SePayEventStatus.REVIEW,
                    codes.isEmpty() ? "Không có mã thanh toán HT hợp lệ" : "Nội dung chứa nhiều mã hóa đơn"); return;
        }
        Invoice invoice = invoices.lockBySepayPaymentCode(codes.iterator().next()).orElse(null);
        if (invoice == null) { finish(event, SePayEventStatus.REVIEW, "Không tìm thấy hóa đơn theo mã thanh toán"); return; }
        event.setInvoice(invoice);
        if (invoice.getStatus() == InvoiceStatus.CANCELLED || invoice.getStatus() == InvoiceStatus.PAID) {
            finish(event, SePayEventStatus.REVIEW, "Hóa đơn đã hủy hoặc đã thanh toán đủ; cần đối soát tiền nhận"); return;
        }
        BigDecimal paid = payments.totalPaid(invoice.getId());
        BigDecimal amount = request.transferAmount();
        if (!validVnd(amount) || amount.compareTo(invoice.getTotalAmount().subtract(paid)) > 0) {
            finish(event, SePayEventStatus.REVIEW, "Số tiền không hợp lệ hoặc vượt dư nợ; chưa tự động ghi thu"); return;
        }
        String reference = blankToNull(request.referenceCode());
        if (reference != null && payments.existsByTransactionId(reference)) {
            finish(event, SePayEventStatus.REVIEW, "Mã tham chiếu đã được ghi thu thủ công; cần đối soát"); return;
        }
        LocalDateTime bankTime;
        try { bankTime = LocalDateTime.parse(request.transactionDate(), BANK_TIME); }
        catch (DateTimeParseException exception) {
            finish(event, SePayEventStatus.REVIEW, "Thời gian giao dịch không hợp lệ"); return;
        }
        Payment payment = new Payment();
        payment.setInvoice(invoice);
        payment.setPaymentCode("SP" + request.id());
        payment.setTransactionId("SEPAY:" + request.id());
        payment.setAmount(amount);
        payment.setPaymentDate(bankTime);
        payment.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        payment.setNotes("SePay tự động xác nhận" + (reference == null ? "" : "; tham chiếu: " + reference));
        // An automated receipt has no human cashier.
        payments.saveAndFlush(payment);
        invoice.setStatus(paid.add(amount).compareTo(invoice.getTotalAmount()) >= 0 ? InvoiceStatus.PAID
                : invoice.getDueDate() != null && invoice.getDueDate().isBefore(LocalDate.now(deviceClock))
                    ? InvoiceStatus.OVERDUE : InvoiceStatus.PENDING);
        invoices.saveAndFlush(invoice);
        finish(event, SePayEventStatus.APPLIED, "Đã ghi nhận khoản thu vào hóa đơn");
    }

    @Override
    public ApiResult<PageResponse<SePayEventResponse>> getEvents(SePayEventStatus status, Pageable pageable) {
        access.requireRoles(UserRole.ADMIN, UserRole.ACCOUNTANT);
        Pageable limited = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100),
                Sort.by(Sort.Order.desc("createTime"), Sort.Order.desc("id")));
        Page<SePayWebhookEvent> page = status == null ? events.findAll(limited) : events.findByStatus(status, limited);
        return ApiResult.success(PageResponse.from(page.map(event -> new SePayEventResponse(event.getId(), event.getProviderTransactionId(),
                event.getInvoice() == null ? null : event.getInvoice().getInvoiceNumber(), event.getTransferAmount(),
                event.getStatus(), event.getReason(), event.getCreateTime()))), "Lấy kết quả đối soát SePay thành công");
    }

    private void finish(SePayWebhookEvent event, SePayEventStatus status, String reason) {
        event.setStatus(status); event.setReason(reason); events.saveAndFlush(event);
    }
    private boolean validVnd(BigDecimal value) {
        return value != null && value.signum() > 0 && value.stripTrailingZeros().scale() <= 0
                && value.compareTo(new BigDecimal("9999999999999")) <= 0;
    }
    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
}
