package com.hungthinh.hungthinh.services.interfaces;

import com.hungthinh.hungthinh.models.dtos.device.DeviceAlertResponse;
import com.hungthinh.hungthinh.models.dtos.device.DeviceCreateRequest;
import com.hungthinh.hungthinh.models.dtos.device.DeviceGetResponse;
import com.hungthinh.hungthinh.models.dtos.device.DeviceUpdateRequest;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import com.hungthinh.hungthinh.models.global.ApiResult;

import java.util.List;
import java.util.UUID;

public interface IDeviceService {

    ApiResult<UUID> createDevice(DeviceCreateRequest request);

    ApiResult<DeviceGetResponse> getDeviceById(UUID deviceId);

    ApiResult<List<DeviceGetResponse>> getDevices(
            String deviceType,
            String location,
            DeviceStatus status
    );

    ApiResult<String> updateDevice(
            UUID deviceId,
            DeviceUpdateRequest request
    );

    ApiResult<String> deleteDevice(UUID deviceId);

    ApiResult<DeviceAlertResponse> getDeviceAlerts(
            Integer warrantyDays,
            Integer maintenanceDays
    );
}
