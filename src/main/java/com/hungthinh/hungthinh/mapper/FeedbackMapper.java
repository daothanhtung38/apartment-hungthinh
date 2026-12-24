package com.hungthinh.hungthinh.mapper;

import com.hungthinh.hungthinh.models.dtos.feedback.FeedbackCreateRequest;
import com.hungthinh.hungthinh.models.dtos.feedback.FeedbackGetResponse;
import com.hungthinh.hungthinh.models.entities.bases.Feedback;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackCategory;
import org.mapstruct.*;

@Mapper(componentModel = "spring", builder = @Builder(disableBuilder = true),
        unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface FeedbackMapper {
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "lastModifiedTime", ignore = true)
    @Mapping(target = "resident", ignore = true)
    @Mapping(target = "apartment", ignore = true)
    @Mapping(target = "assignedTo", ignore = true)
    @Mapping(target = "response", ignore = true)
    @Mapping(target = "status", constant = "PENDING")
    Feedback toEntity(FeedbackCreateRequest request);

    @Mapping(target = "residentId", source = "resident.id")
    @Mapping(target = "residentUsername", source = "resident.username")
    @Mapping(target = "apartmentNumber", source = "apartment.apartmentNumber")
    @Mapping(target = "block", source = "apartment.block")
    @Mapping(target = "assignedToId", source = "assignedTo.id")
    @Mapping(target = "assignedToUsername", source = "assignedTo.username")
    @Mapping(target = "statusDisplay", expression = "java(feedback.getStatus().getDisplayName())")
    @Mapping(target = "categoryDisplay", source = "category", qualifiedByName = "categoryDisplay")
    FeedbackGetResponse toResponse(Feedback feedback);

    @Named("categoryDisplay")
    default String categoryDisplay(String category) {
        if (category == null) {
            return null;
        }
        for (FeedbackCategory value : FeedbackCategory.values()) {
            if (value.name().equals(category) || value.getDisplayName().equals(category)) {
                return value.getDisplayName();
            }
        }
        return category;
    }
}
