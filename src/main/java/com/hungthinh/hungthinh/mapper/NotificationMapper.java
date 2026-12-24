package com.hungthinh.hungthinh.mapper;

import com.hungthinh.hungthinh.models.dtos.notification.NotificationCreateRequest;
import com.hungthinh.hungthinh.models.dtos.notification.NotificationGetResponse;
import com.hungthinh.hungthinh.models.entities.bases.Notification;
import com.hungthinh.hungthinh.models.entities.enums.Priority;
import org.mapstruct.*;

@Mapper(componentModel = "spring", builder = @Builder(disableBuilder = true),
        unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface NotificationMapper {
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "lastModifiedTime", ignore = true)
    @Mapping(target = "sender", ignore = true)
    @Mapping(target = "sendTime", ignore = true)
    @Mapping(target = "priority", defaultValue = "NORMAL")
    Notification toEntity(NotificationCreateRequest request);

    @Mapping(target = "senderId", source = "sender.id")
    @Mapping(target = "senderUsername", source = "sender.username")
    @Mapping(target = "targetTypeDisplay", expression = "java(notification.getTargetType().getDisplayName())")
    @Mapping(target = "priority", defaultValue = "NORMAL")
    @Mapping(target = "priorityDisplay", source = "priority", qualifiedByName = "priorityDisplay")
    NotificationGetResponse toResponse(Notification notification);

    @Named("priorityDisplay")
    default String priorityDisplay(Priority priority) {
        return (priority == null ? Priority.NORMAL : priority).getDisplayName();
    }
}
