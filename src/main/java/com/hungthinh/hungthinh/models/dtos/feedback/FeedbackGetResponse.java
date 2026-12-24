package com.hungthinh.hungthinh.models.dtos.feedback;

import com.hungthinh.hungthinh.models.entities.enums.FeedbackStatus;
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
public class FeedbackGetResponse {
    private UUID id;
    private String title;
    private String content;
    private UUID residentId;
    private String residentUsername;
    private String apartmentNumber;
    private String block;
    private String category;
    private String categoryDisplay;
    private FeedbackStatus status;
    private String statusDisplay;
    private String response;
    private UUID assignedToId;
    private String assignedToUsername;
    private LocalDateTime createTime;
    private LocalDateTime lastModifiedTime;
}
