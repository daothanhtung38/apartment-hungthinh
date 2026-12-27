package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Payment;
import com.hungthinh.hungthinh.models.entities.enums.PaymentMethod;
import com.hungthinh.hungthinh.models.global.ApiResult;
import lombok.Builder;
import lombok.Data;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    @org.springframework.data.jpa.repository.Query("select coalesce(sum(p.amount), 0) from Payment p where p.invoice.id = :invoiceId")
    java.math.BigDecimal totalPaid(@org.springframework.data.repository.query.Param("invoiceId") UUID invoiceId);

    List<Payment> findByInvoiceIdIn(Collection<UUID> invoiceIds);

    // Lấy thanh toán theo hóa đơn
    List<Payment> findByInvoiceId(UUID invoiceId);

    // Lấy thanh toán theo tháng năm
    List<Payment> findByInvoiceMonthAndInvoiceYear(Integer month, Integer year);

    // Lấy thanh toán theo tháng/năm và block
    List<Payment> findByInvoiceMonthAndInvoiceYearAndInvoiceApartmentBlock(
            Integer month, Integer year, String block);

    // Tìm thanh toán theo mã thanh toán
    Optional<Payment> findByPaymentCode(String paymentCode);

    // Tìm thanh toán theo mã giao dịch
    Optional<Payment> findByTransactionId(String transactionId);

    // Lấy thanh toán theo phương thức thanh toán
    List<Payment> findByPaymentMethod(PaymentMethod paymentMethod);

    // Lấy thanh toán theo số căn hộ
    List<Payment> findByInvoiceApartmentApartmentNumber(String apartmentNumber);

    // Lấy thanh toán theo ID căn hộ
    List<Payment> findByInvoiceApartmentId(UUID apartmentId);

    // Lấy thanh toán theo số hóa đơn
    List<Payment> findByInvoiceInvoiceNumber(String invoiceNumber);

    // Lấy thanh toán theo căn hộ và tháng/năm
    List<Payment> findByInvoiceApartmentApartmentNumberAndInvoiceMonthAndInvoiceYear(
            String apartmentNumber, Integer month, Integer year);

    // Lấy thanh toán theo phương thức và căn hộ
    List<Payment> findByPaymentMethodAndInvoiceApartmentApartmentNumber(
            PaymentMethod paymentMethod, String apartmentNumber);

    // Kiểm tra thanh toán đã tồn tại cho hóa đơn chưa
    boolean existsByInvoiceId(UUID invoiceId);

    // Kiểm tra mã thanh toán đã tồn tại chưa
    boolean existsByPaymentCode(String paymentCode);

    // Kiểm tra mã giao dịch đã tồn tại chưa
    boolean existsByTransactionId(String transactionId);

}
