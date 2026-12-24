package com.hungthinh.hungthinh.services.interfaces;

import com.hungthinh.hungthinh.models.dtos.feedback.*;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackCategory;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackStatus;
import com.hungthinh.hungthinh.models.global.ApiResult;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface IFeedbackService {
    ApiResult<UUID> createFeedback(FeedbackCreateRequest request);
    ApiResult<FeedbackGetResponse> getFeedback(UUID id);
    ApiResult<List<FeedbackGetResponse>> getFeedbacks(String apartmentNumber, FeedbackCategory category,
            FeedbackStatus status, UUID residentId, UUID assignedToId, LocalDate fromDate, LocalDate toDate);
    ApiResult<String> assignFeedback(UUID id, FeedbackAssignRequest request);
    ApiResult<String> updateResponse(UUID id, FeedbackResponseRequest request);
    ApiResult<String> updateStatus(UUID id, FeedbackStatusUpdateRequest request);
    ApiResult<List<FeedbackCategoryResponse>> getCategories();
    ApiResult<List<FeedbackAssigneeResponse>> getAssignees();
}
