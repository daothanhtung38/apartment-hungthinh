package com.hungthinh.hungthinh.models.dtos.payment;
import java.math.BigDecimal;
public record VietQrResponse(String invoiceNumber, String bankBin, String accountNumber, String accountName,
                             BigDecimal amount, String transferContent, String qrImageUrl) {}
