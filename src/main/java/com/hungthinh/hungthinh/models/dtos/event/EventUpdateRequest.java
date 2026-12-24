package com.hungthinh.hungthinh.models.dtos.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** PUT replaces editable fields; visibility must be explicitly supplied. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventUpdateRequest {
    @NotBlank(message = "Vui lòng nhập tiêu đề sự kiện")
    @Size(max = 200, message = "Tiêu đề sự kiện tối đa 200 ký tự")
    private String title;

    @Size(max = 10000, message = "Mô tả tối đa 10000 ký tự")
    private String description;

    @NotNull(message = "Vui lòng chọn thời gian bắt đầu")
    private LocalDateTime startTime;

    private LocalDateTime endTime;

    @Size(max = 200, message = "Địa điểm tối đa 200 ký tự")
    private String location;

    @Size(max = 50, message = "Loại sự kiện tối đa 50 ký tự")
    private String eventType;

    @NotNull(message = "Vui lòng chọn quyền công khai của sự kiện")
    private Boolean isPublic;
}
