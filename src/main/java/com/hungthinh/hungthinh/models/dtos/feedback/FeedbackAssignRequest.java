package com.hungthinh.hungthinh.models.dtos.feedback;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FeedbackAssignRequest {
    @NotNull(message = "Vui lòng chọn nhân sự xử lý")
    private UUID assignedToId;
}
