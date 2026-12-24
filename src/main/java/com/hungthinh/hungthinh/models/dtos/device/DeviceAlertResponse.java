package com.hungthinh.hungthinh.models.dtos.device;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceAlertResponse {
    private LocalDate asOfDate;
    private Integer warrantyDays;
    private Integer maintenanceDays;

    private List<DeviceGetResponse> warrantyAlerts;
    private List<DeviceGetResponse> maintenanceAlerts;
}
