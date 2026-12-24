package com.hungthinh.hungthinh.models.dtos.device;

import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** Full replacement of editable fields; null clears an optional value. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceUpdateRequest {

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

    @NotNull(message = "Vui lòng chọn trạng thái thiết bị")
    private DeviceStatus status;
}
