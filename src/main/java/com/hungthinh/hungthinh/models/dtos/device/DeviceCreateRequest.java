package com.hungthinh.hungthinh.models.dtos.device;

import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import jakarta.validation.constraints.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceCreateRequest {

    // Retained for compatibility; client input is ignored. The server derives it from the ID.
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String deviceCode;

    @NotBlank(message = "Vui lòng nhập tên thiết bị")
    @Size(max = 200, message = "Tên thiết bị tối đa 200 ký tự")
    private String deviceName;

    @Size(max = 200, message = "Vị trí tối đa 200 ký tự")
    private String location;

    @Size(max = 100, message = "Loại thiết bị tối đa 100 ký tự")
    private String deviceType;

    @PastOrPresent(message = "Ngày lắp đặt không được ở tương lai")
    private LocalDate installationDate;

    private LocalDate warrantyExpiry;

    @Positive(message = "Chu kỳ bảo trì phải lớn hơn 0")
    private Integer maintenanceCycleDays;

    @PastOrPresent(message = "Ngày bảo trì gần nhất không được ở tương lai")
    private LocalDate lastMaintenanceDate;

    private DeviceStatus status;
}
