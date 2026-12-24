package com.hungthinh.hungthinh.models.dtos.feedback;

import com.hungthinh.hungthinh.models.entities.enums.FeedbackCategory;

public record FeedbackCategoryResponse(FeedbackCategory code, String displayName) {
}
