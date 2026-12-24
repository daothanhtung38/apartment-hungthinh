package com.hungthinh.hungthinh.services.interfaces;

import com.hungthinh.hungthinh.models.dtos.event.EventCreateRequest;
import com.hungthinh.hungthinh.models.dtos.event.EventGetResponse;
import com.hungthinh.hungthinh.models.dtos.event.EventUpdateRequest;
import com.hungthinh.hungthinh.models.global.ApiResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface IEventService {
    ApiResult<UUID> createEvent(EventCreateRequest request);
    ApiResult<EventGetResponse> getEvent(UUID id);
    ApiResult<List<EventGetResponse>> getEvents(LocalDateTime fromTime, LocalDateTime toTime,
            Boolean isPublic, String eventType);
    ApiResult<String> updateEvent(UUID id, EventUpdateRequest request);
    ApiResult<String> deleteEvent(UUID id);
}
