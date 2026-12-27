package com.hungthinh.hungthinh.models.dtos.invoice;


import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceBulkCreateRequest {
    @NotNull(message = "Vui lòng chọn tháng")
    @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(12)
    private Integer month;

    @NotNull(message = "Vui lòng chọn năm")
    @jakarta.validation.constraints.Min(1900) @jakarta.validation.constraints.Max(9999)
    private Integer year;

    @Builder.Default
    private BigDecimal managementFee = BigDecimal.ZERO;

    @Builder.Default
    private BigDecimal waterFee = BigDecimal.ZERO;

    @Builder.Default
    private BigDecimal electricityFee = BigDecimal.ZERO;

    @Builder.Default
    private BigDecimal parkingFee = BigDecimal.ZERO;

    @Builder.Default
    private BigDecimal otherFee = BigDecimal.ZERO;

    private LocalDate dueDate;
}
