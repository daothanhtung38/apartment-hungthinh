package com.hungthinh.hungthinh.models.dtos.feedback;

import com.hungthinh.hungthinh.models.entities.enums.FeedbackStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FeedbackStatusUpdateRequest {
    @NotNull(message = "Vui lòng chọn trạng thái phản ánh")
    private FeedbackStatus status;

    @Size(max = 5000, message = "Nội dung trả lời tối đa 5000 ký tự")
    private String response;
}
