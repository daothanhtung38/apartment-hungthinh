package com.hungthinh.hungthinh.models.dtos.device;

import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceGetResponse {
    private UUID id;
    private String deviceCode;
    private String deviceName;
    private String location;
    private String deviceType;

    private LocalDate installationDate;
    private LocalDate warrantyExpiry;
    private Integer maintenanceCycleDays;
    private LocalDate lastMaintenanceDate;

    private DeviceStatus status;
    private String statusDisplay;

    private LocalDate nextMaintenanceDate;
    private Long daysUntilWarrantyExpiry;
    private Long daysUntilMaintenance;

    private String warrantyState;
    private String maintenanceState;
}
