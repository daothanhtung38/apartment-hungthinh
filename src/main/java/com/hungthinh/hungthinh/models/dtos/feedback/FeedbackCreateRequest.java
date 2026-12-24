package com.hungthinh.hungthinh.models.dtos.feedback;

import com.hungthinh.hungthinh.models.entities.enums.FeedbackCategory;
import jakarta.validation.constraints.NotBlank;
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
public class FeedbackCreateRequest {
    @NotBlank(message = "Vui lòng chọn căn hộ")
    @Size(max = 20, message = "Số căn hộ tối đa 20 ký tự")
    private String apartmentNumber;

    @NotBlank(message = "Vui lòng nhập tiêu đề phản ánh")
    @Size(max = 200, message = "Tiêu đề tối đa 200 ký tự")
    private String title;

    @NotBlank(message = "Vui lòng nhập nội dung phản ánh")
    @Size(max = 5000, message = "Nội dung phản ánh tối đa 5000 ký tự")
    private String content;

    @NotNull(message = "Vui lòng chọn danh mục phản ánh")
    private FeedbackCategory category;
}
