package com.hungthinh.hungthinh.models.dtos.invoice;


import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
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
public class InvoiceCreateRequest {
    @NotNull(message = "Vui lòng chọn căn hộ")
    private String apartmentNumber;

    @NotNull(message = "Vui lòng chọn tháng")
    @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(12)
    private Integer month;

    @NotNull(message = "Vui lòng chọn năm")
    @jakarta.validation.constraints.Min(1900) @jakarta.validation.constraints.Max(9999)
    private Integer year;

    @PositiveOrZero(message = "Phí quản lý không được âm")
    @Builder.Default
    private BigDecimal managementFee = BigDecimal.ZERO;

    @PositiveOrZero(message = "Phí nước không được âm")
    @Builder.Default
    private BigDecimal waterFee = BigDecimal.ZERO;

    @PositiveOrZero(message = "Phí điện không được âm")
    @Builder.Default
    private BigDecimal electricityFee = BigDecimal.ZERO;

    @PositiveOrZero(message = "Phí gửi xe không được âm")
    @Builder.Default
    private BigDecimal parkingFee = BigDecimal.ZERO;

    @PositiveOrZero(message = "Phí khác không được âm")
    @Builder.Default
    private BigDecimal otherFee = BigDecimal.ZERO;

    private LocalDate dueDate;
}
