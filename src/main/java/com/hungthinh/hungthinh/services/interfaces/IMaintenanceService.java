package com.hungthinh.hungthinh.services.interfaces;

import com.hungthinh.hungthinh.models.dtos.maintenance.*;
import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import com.hungthinh.hungthinh.models.global.ApiResult;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface IMaintenanceService {
    ApiResult<UUID> createMaintenance(MaintenanceCreateRequest request);
    ApiResult<MaintenanceGetResponse> getMaintenance(UUID id);
    ApiResult<List<MaintenanceGetResponse>> getMaintenances(UUID deviceId, UUID technicianId,
            MaintenanceStatus status, LocalDate fromDate, LocalDate toDate);
    ApiResult<String> updateMaintenance(UUID id, MaintenanceUpdateRequest request);
    ApiResult<String> assignTechnician(UUID id, MaintenanceAssignRequest request);
    ApiResult<String> updateStatus(UUID id, MaintenanceStatusUpdateRequest request);
    ApiResult<String> updateCost(UUID id, MaintenanceCostUpdateRequest request);
    ApiResult<List<MaintenanceTechnicianResponse>> getTechnicians();
}
