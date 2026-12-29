package com.hungthinh.hungthinh.models.dtos.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
@lombok.Builder(toBuilder = true)
public record SePayWebhookRequest(
        @NotNull @PositiveOrZero Long id,
        @NotBlank @Size(max = 100) String gateway,
        @NotBlank @Size(max = 50) String transactionDate,
        @NotBlank @Size(max = 100) String accountNumber,
        @Size(max = 100) String code,
        @Size(max = 4000) String content,
        @NotBlank @Pattern(regexp = "in|out") String transferType,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal transferAmount,
        @Size(max = 100) String subAccount,
        @Size(max = 100) String referenceCode) { }
