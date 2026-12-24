package com.hungthinh.hungthinh.models.dtos.notification;

import com.hungthinh.hungthinh.models.entities.enums.Priority;
import com.hungthinh.hungthinh.models.entities.enums.TargetType;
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
public class NotificationGetResponse {
    private UUID id;
    private String title;
    private String content;
    private UUID senderId;
    private String senderUsername;
    private TargetType targetType;
    private String targetTypeDisplay;
    private String targetValue;
    private String targetBlock;
    private LocalDateTime sendTime;
    private Priority priority;
    private String priorityDisplay;
}
