package com.hungthinh.hungthinh.models.dtos.maintenance;

import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MaintenanceGetResponse {
    private UUID id;
    private UUID deviceId;
    private String deviceCode;
    private String deviceName;
    private String location;
    private UUID technicianId;
    private String technicianUsername;
    private String description;
    private LocalDate scheduledDate;
    private LocalDate completedDate;
    private String maintenanceType;
    private MaintenanceStatus status;
    private String statusDisplay;
    private BigDecimal cost;
    private String notes;
}
