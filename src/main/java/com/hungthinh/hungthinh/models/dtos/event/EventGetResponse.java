package com.hungthinh.hungthinh.models.dtos.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventGetResponse {
    private UUID id;
    private String title;
    private String description;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String location;
    private String eventType;
    private Boolean isPublic;
    private UUID createdById;
    private String createdByUsername;
    private LocalDateTime createTime;
    private LocalDateTime lastModifiedTime;
}
