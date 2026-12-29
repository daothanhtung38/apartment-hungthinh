package com.hungthinh.hungthinh.mapper;

import com.hungthinh.hungthinh.models.dtos.maintenance.MaintenanceCreateRequest;
import com.hungthinh.hungthinh.models.dtos.maintenance.MaintenanceGetResponse;
import com.hungthinh.hungthinh.models.dtos.maintenance.MaintenanceUpdateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Maintenance;
import org.mapstruct.*;

@Mapper(componentModel = "spring", builder = @Builder(disableBuilder = true),
        unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface MaintenanceMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "lastModifiedTime", ignore = true)
    @Mapping(target = "device", ignore = true)
    @Mapping(target = "technician", ignore = true)
    @Mapping(target = "status", constant = "SCHEDULED")
    @Mapping(target = "completedDate", ignore = true)
    @Mapping(target = "previousDeviceStatus", ignore = true)
    @Mapping(target = "cost", ignore = true)
    @Mapping(target = "allocatedBlockId", ignore = true)
    Maintenance toEntity(MaintenanceCreateRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "lastModifiedTime", ignore = true)
    @Mapping(target = "device", ignore = true)
    @Mapping(target = "technician", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "completedDate", ignore = true)
    @Mapping(target = "previousDeviceStatus", ignore = true)
    @Mapping(target = "cost", ignore = true)
    @Mapping(target = "allocatedBlockId", ignore = true)
    void updateEntity(MaintenanceUpdateRequest request, @MappingTarget Maintenance maintenance);

    @Mapping(target = "deviceId", source = "device.id")
    @Mapping(target = "deviceCode", source = "device.deviceCode")
    @Mapping(target = "deviceName", source = "device.deviceName")
    @Mapping(target = "location", source = "device.location")
    @Mapping(target = "technicianId", source = "technician.id")
    @Mapping(target = "technicianUsername", source = "technician.username")
    @Mapping(target = "statusDisplay", expression = "java(maintenance.getStatus().getDisplayName())")
    MaintenanceGetResponse toResponse(Maintenance maintenance);
}
