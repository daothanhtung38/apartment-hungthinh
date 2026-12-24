package com.hungthinh.hungthinh.models.dtos.feedback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FeedbackResponseRequest {
    @NotBlank(message = "Vui lòng nhập nội dung trả lời")
    @Size(max = 5000, message = "Nội dung trả lời tối đa 5000 ký tự")
    private String response;
}
