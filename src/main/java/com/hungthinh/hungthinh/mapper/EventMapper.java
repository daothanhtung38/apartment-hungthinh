package com.hungthinh.hungthinh.mapper;

import com.hungthinh.hungthinh.models.dtos.event.EventCreateRequest;
import com.hungthinh.hungthinh.models.dtos.event.EventGetResponse;
import com.hungthinh.hungthinh.models.dtos.event.EventUpdateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Event;
import org.mapstruct.*;

@Mapper(componentModel = "spring", builder = @Builder(disableBuilder = true),
        unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface EventMapper {
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "lastModifiedTime", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "isPublic", defaultValue = "true")
    Event toEntity(EventCreateRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "lastModifiedTime", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    void updateEntity(EventUpdateRequest request, @MappingTarget Event event);

    @Mapping(target = "createdById", source = "createdBy.id")
    @Mapping(target = "createdByUsername", source = "createdBy.username")
    EventGetResponse toResponse(Event event);
}
