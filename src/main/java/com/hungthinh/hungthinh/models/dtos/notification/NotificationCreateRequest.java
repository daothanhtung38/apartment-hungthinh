package com.hungthinh.hungthinh.models.dtos.notification;

import com.hungthinh.hungthinh.models.entities.enums.Priority;
import com.hungthinh.hungthinh.models.entities.enums.TargetType;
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
public class NotificationCreateRequest {
    @NotBlank(message = "Vui lòng nhập tiêu đề thông báo")
    @Size(max = 200, message = "Tiêu đề thông báo tối đa 200 ký tự")
    private String title;

    @NotBlank(message = "Vui lòng nhập nội dung thông báo")
    @Size(max = 10000, message = "Nội dung thông báo tối đa 10000 ký tự")
    private String content;

    @NotNull(message = "Vui lòng chọn phạm vi gửi")
    private TargetType targetType;

    @Size(max = 50, message = "Giá trị phạm vi gửi tối đa 50 ký tự")
    private String targetValue;

    @Size(max = 10, message = "Block tối đa 10 ký tự")
    private String targetBlock;

    private Priority priority;
}
