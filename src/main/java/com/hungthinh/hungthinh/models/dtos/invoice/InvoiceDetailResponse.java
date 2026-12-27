package com.hungthinh.hungthinh.models.dtos.invoice;
import com.hungthinh.hungthinh.models.entities.enums.InvoiceStatus;
import com.hungthinh.hungthinh.models.dtos.payment.PaymentGetsResponse;
import java.math.BigDecimal;
import java.util.List;
public record InvoiceDetailResponse(InvoiceGetsResponse invoice, InvoiceStatus status,
                                    BigDecimal paidAmount, BigDecimal outstandingAmount,
                                    List<PaymentGetsResponse> payments) {}
