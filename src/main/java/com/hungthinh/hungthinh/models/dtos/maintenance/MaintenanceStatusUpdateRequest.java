package com.hungthinh.hungthinh.models.dtos.maintenance;

import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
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
public class MaintenanceStatusUpdateRequest {
    @NotNull(message = "Vui lòng chọn trạng thái bảo trì")
    private MaintenanceStatus status;

    @PastOrPresent(message = "Ngày hoàn thành không được ở tương lai")
    private LocalDate completedDate;

    @DecimalMin(value = "0", message = "Chi phí bảo trì không được âm")
    @Digits(integer = 13, fraction = 2, message = "Chi phí tối đa 13 chữ số nguyên và 2 chữ số thập phân")
    private BigDecimal cost;

    @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
    private String notes;
}
