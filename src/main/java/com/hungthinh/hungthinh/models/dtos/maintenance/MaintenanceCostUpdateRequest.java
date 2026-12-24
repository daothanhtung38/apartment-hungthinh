package com.hungthinh.hungthinh.models.dtos.maintenance;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MaintenanceCostUpdateRequest {
    @NotNull(message = "Vui lòng nhập chi phí bảo trì")
    @DecimalMin(value = "0", message = "Chi phí bảo trì không được âm")
    @Digits(integer = 13, fraction = 2, message = "Chi phí tối đa 13 chữ số nguyên và 2 chữ số thập phân")
    private BigDecimal cost;
}
