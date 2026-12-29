package com.hungthinh.hungthinh.models.dtos.payment;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record SePayQrRequest(@Positive @Digits(integer = 13, fraction = 2) BigDecimal amount) { }
