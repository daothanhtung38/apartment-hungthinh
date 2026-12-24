package com.hungthinh.hungthinh.models.dtos.maintenance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

/** Replaces schedule details. A null technicianId unassigns a scheduled job. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MaintenanceUpdateRequest {
    @NotBlank(message = "Vui lòng nhập nội dung bảo trì")
    @Size(max = 5000, message = "Nội dung bảo trì tối đa 5000 ký tự")
    private String description;

    @NotNull(message = "Vui lòng chọn ngày bảo trì")
    private LocalDate scheduledDate;

    private UUID technicianId;

    @Size(max = 50, message = "Loại bảo trì tối đa 50 ký tự")
    private String maintenanceType;

    @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
    private String notes;
}
