package com.hungthinh.hungthinh.models.dtos.vote;

import com.hungthinh.hungthinh.models.entities.enums.VoteType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** Also used to fully replace an unpublished draft. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VoteCreateRequest {
    @NotBlank(message = "Vui lòng nhập tiêu đề biểu quyết")
    @Size(max = 200, message = "Tiêu đề tối đa 200 ký tự")
    private String title;

    @Size(max = 10000, message = "Mô tả tối đa 10000 ký tự")
    private String description;

    @NotNull(message = "Vui lòng chọn thời gian bắt đầu")
    private LocalDateTime startDate;

    @NotNull(message = "Vui lòng chọn thời gian kết thúc")
    private LocalDateTime endDate;

    @NotNull(message = "Vui lòng chọn loại biểu quyết")
    private VoteType voteType;

    @Size(max = 50, message = "Tối đa 50 phương án")
    private List<@NotBlank(message = "Phương án không được trống")
            @Size(max = 500, message = "Phương án tối đa 500 ký tự") String> options;
}
