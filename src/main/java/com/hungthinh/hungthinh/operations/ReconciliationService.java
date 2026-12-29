package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.configunation.SePayProperties;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.global.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.redis.InvalidateCaches;
import com.hungthinh.hungthinh.repositories.*;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReconciliationService {
  private final EntityManager em;
  private final AccessPolicy access;
  private final InvoiceRepository invoices;
  private final PaymentRepository payments;
  private final AuditTrail audit;
  private final SePayProperties settings;
  private final Clock deviceClock;

  public record Resolution(
      @NotBlank @Pattern(regexp = "APPLY|IGNORE") String action,
      UUID invoiceId,
      @NotBlank @Size(min = 5, max = 300) String reason) {}

  public record EventView(
      UUID id,
      Long transactionId,
      UUID invoiceId,
      String invoiceNumber,
      BigDecimal amount,
      String status,
      String reason,
      String referenceCode,
      String bankGateway,
      String accountNumber,
      String content,
      LocalDateTime receivedAt) {}

  public PageResponse<EventView> events(
      String status, LocalDate from, LocalDate to, String invoiceNumber, Pageable pageable) {
    access.requireRoles(UserRole.ADMIN, UserRole.ACCOUNTANT);
    if (from != null && to != null && from.isAfter(to))
      throw new UserMessageException("Khoảng ngày không hợp lệ");
    var cb = em.getCriteriaBuilder();
    var cq = cb.createQuery(SePayWebhookEvent.class);
    var root = cq.from(SePayWebhookEvent.class);
    var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
    if (status != null && !status.isBlank()) {
      try {
        predicates.add(cb.equal(root.get("status"), SePayEventStatus.valueOf(status)));
      } catch (IllegalArgumentException e) {
        throw new UserMessageException("Trạng thái không hợp lệ");
      }
    }
    if (from != null)
      predicates.add(cb.greaterThanOrEqualTo(root.get("createTime"), from.atStartOfDay()));
    if (to != null) {
      if (to.equals(LocalDate.MAX)) throw new UserMessageException("Ngày không hợp lệ");
      predicates.add(cb.lessThan(root.get("createTime"), to.plusDays(1).atStartOfDay()));
    }
    if (invoiceNumber != null && !invoiceNumber.isBlank())
      predicates.add(cb.equal(root.get("invoice").get("invoiceNumber"), invoiceNumber.trim()));
    cq.where(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new))
        .orderBy(cb.desc(root.get("createTime")), cb.desc(root.get("id")));
    long total =
        em.createQuery(
                ((org.hibernate.query.criteria.JpaCriteriaQuery<SePayWebhookEvent>) cq)
                    .createCountQuery())
            .getSingleResult();
    int size = Math.min(100, pageable.getPageSize());
    var page = PageRequest.of(pageable.getPageNumber(), size);
    var rows =
        em.createQuery(cq)
            .setFirstResult(Math.toIntExact(page.getOffset()))
            .setMaxResults(size)
            .getResultList();
    return PageResponse.from(new PageImpl<>(rows.stream().map(this::view).toList(), page, total));
  }

  @Transactional
  @InvalidateCaches({"financial"})
  public void resolve(UUID id, Resolution request) {
    var actor = access.requireRoles(UserRole.ADMIN, UserRole.ACCOUNTANT);
    var event = em.find(SePayWebhookEvent.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (event == null) throw new UserMessageException("Giao dịch không tồn tại");
    if (event.getStatus() == SePayEventStatus.RECONCILED
        || event.getStatus() == SePayEventStatus.REJECTED) return;
    if (event.getStatus() != SePayEventStatus.REVIEW)
      throw new UserMessageException("Chỉ đối soát giao dịch REVIEW");
    if ("IGNORE".equals(request.action())) {
      event.setStatus(SePayEventStatus.REJECTED);
      event.setReason(request.reason().trim());
      audit.record(
          "sepay.reject",
          id,
          Map.of("status", "REVIEW"),
          Map.of("status", "REJECTED", "reason", request.reason()));
      return;
    }
    if (!"APPLY".equals(request.action()) || request.invoiceId() == null)
      throw new UserMessageException("Chọn hóa đơn nhận khoản thu");
    if (!"in".equals(event.getTransferType())
        || !settings.getAccountNumber().equals(event.getAccountNumber().trim())
        || !settings.getBankGateway().equalsIgnoreCase(event.getBankGateway().trim())
        || (event.getSubAccount() != null && !event.getSubAccount().isBlank()))
      throw new UserMessageException(
          "Tài khoản nhận không khớp; không thể tự ghi thu cho giao dịch này");
    var invoice =
        invoices
            .lockById(request.invoiceId())
            .orElseThrow(() -> new UserMessageException("Hóa đơn không tồn tại"));
    if (invoice.getStatus() == InvoiceStatus.CANCELLED || invoice.getStatus() == InvoiceStatus.PAID)
      throw new UserMessageException("Hóa đơn đã hủy hoặc đã thu đủ");
    BigDecimal amount = event.getTransferAmount(), paid = payments.totalPaid(invoice.getId());
    if (amount.signum() <= 0
        || amount.stripTrailingZeros().scale() > 0
        || amount.compareTo(invoice.getTotalAmount().subtract(paid)) > 0)
      throw new UserMessageException(
          "Số tiền vượt dư nợ hoặc không hợp lệ; cần xử lý tiền thừa riêng");
    if (payments.existsByTransactionId("SEPAY:" + event.getProviderTransactionId())
        || (event.getReferenceCode() != null
            && !event.getReferenceCode().isBlank()
            && payments.existsByTransactionId(event.getReferenceCode())))
      throw new UserMessageException(
          "Giao dịch đã có khoản thu; hãy đối chiếu và bỏ qua thay vì ghi thêm");
    var payment = new Payment();
    payment.setInvoice(invoice);
    payment.setAmount(amount);
    payment.setPaymentDate(LocalDateTime.now(deviceClock));
    payment.setPaymentCode("SP" + event.getProviderTransactionId());
    payment.setTransactionId("SEPAY:" + event.getProviderTransactionId());
    payment.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
    payment.setReceivedBy(actor);
    payment.setNotes("Đối soát: " + request.reason().trim());
    payments.saveAndFlush(payment);
    invoice.setStatus(
        paid.add(amount).compareTo(invoice.getTotalAmount()) >= 0
            ? InvoiceStatus.PAID
            : invoice.getDueDate() != null
                    && invoice.getDueDate().isBefore(LocalDate.now(deviceClock))
                ? InvoiceStatus.OVERDUE
                : InvoiceStatus.PENDING);
    event.setInvoice(invoice);
    event.setStatus(SePayEventStatus.RECONCILED);
    event.setReason(request.reason().trim());
    audit.record(
        "sepay.reconcile",
        id,
        Map.of("status", "REVIEW"),
        Map.of("invoice", invoice.getId(), "amount", amount, "reason", request.reason()));
  }

  private EventView view(SePayWebhookEvent e) {
    return new EventView(
        e.getId(),
        e.getProviderTransactionId(),
        e.getInvoice() == null ? null : e.getInvoice().getId(),
        e.getInvoice() == null ? null : e.getInvoice().getInvoiceNumber(),
        e.getTransferAmount(),
        e.getStatus().name(),
        e.getReason(),
        e.getReferenceCode(),
        e.getBankGateway(),
        e.getAccountNumber(),
        e.getTransferContent(),
        e.getCreateTime());
  }
}
