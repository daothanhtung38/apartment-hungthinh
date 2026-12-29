package com.hungthinh.hungthinh.models.dtos.payment;

import com.hungthinh.hungthinh.models.entities.enums.SePayEventStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record SePayEventResponse(UUID id, Long transactionId, String invoiceNumber, BigDecimal amount,
        SePayEventStatus status, String reason, LocalDateTime receivedAt) { }
