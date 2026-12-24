package com.hungthinh.hungthinh.models.dtos.feedback;

import com.hungthinh.hungthinh.models.entities.enums.UserRole;

import java.util.UUID;

public record FeedbackAssigneeResponse(UUID id, String username, UserRole role) {
}
