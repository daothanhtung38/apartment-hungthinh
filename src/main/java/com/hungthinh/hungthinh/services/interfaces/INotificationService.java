package com.hungthinh.hungthinh.services.interfaces;

import com.hungthinh.hungthinh.models.dtos.notification.*;
import com.hungthinh.hungthinh.models.entities.enums.Priority;
import com.hungthinh.hungthinh.models.entities.enums.TargetType;
import com.hungthinh.hungthinh.models.global.ApiResult;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface INotificationService {
    ApiResult<NotificationSendResponse> sendNotification(NotificationCreateRequest request);
    ApiResult<NotificationGetResponse> updateNotification(UUID id, NotificationCreateRequest request);
    ApiResult<String> deleteNotification(UUID id);
    ApiResult<NotificationGetResponse> getNotification(UUID id);
    ApiResult<List<NotificationGetResponse>> getNotifications(TargetType targetType, Priority priority,
            LocalDate fromDate, LocalDate toDate);
    ApiResult<List<NotificationGetResponse>> getMyNotifications(Priority priority, LocalDate fromDate, LocalDate toDate);
    ApiResult<List<NotificationTargetResponse>> getTargets();
}
