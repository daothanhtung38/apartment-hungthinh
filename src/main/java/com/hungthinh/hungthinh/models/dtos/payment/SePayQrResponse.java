package com.hungthinh.hungthinh.models.dtos.payment;

import java.math.BigDecimal;

public record SePayQrResponse(String provider, String invoiceNumber, String bankCode, String accountNumber,
        String accountName, BigDecimal amount, String transferContent, String qrImageUrl) { }
