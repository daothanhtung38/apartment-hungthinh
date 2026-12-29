package com.hungthinh.hungthinh.mapper;

import com.hungthinh.hungthinh.models.dtos.device.DeviceCreateRequest;
import com.hungthinh.hungthinh.models.dtos.device.DeviceGetResponse;
import com.hungthinh.hungthinh.models.dtos.device.DeviceUpdateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Device;
import org.mapstruct.*;

@Mapper(
        componentModel = "spring",
        builder = @Builder(disableBuilder = true),
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface DeviceMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "deviceCode", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "lastModifiedTime", ignore = true)
    @Mapping(target = "status", defaultValue = "ACTIVE")
    @Mapping(target = "buildingBlockId", ignore = true)
    Device toEntity(DeviceCreateRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "deviceCode", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "lastModifiedTime", ignore = true)
    @BeanMapping(
            nullValuePropertyMappingStrategy =
                    NullValuePropertyMappingStrategy.SET_TO_NULL
    )
    @Mapping(target = "buildingBlockId", ignore = true)
    void updateEntity(
            DeviceUpdateRequest request,
            @MappingTarget Device device
    );

    @Mapping(
            target = "statusDisplay",
            expression = "java(device.getStatus().getDisplayName())"
    )
    @Mapping(target = "nextMaintenanceDate", ignore = true)
    @Mapping(target = "daysUntilWarrantyExpiry", ignore = true)
    @Mapping(target = "daysUntilMaintenance", ignore = true)
    @Mapping(target = "warrantyState", ignore = true)
    @Mapping(target = "maintenanceState", ignore = true)
    DeviceGetResponse toResponse(Device device);
}
