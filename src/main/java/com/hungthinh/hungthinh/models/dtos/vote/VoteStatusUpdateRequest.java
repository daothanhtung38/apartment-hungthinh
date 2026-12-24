package com.hungthinh.hungthinh.models.dtos.vote;

import com.hungthinh.hungthinh.models.entities.enums.VoteStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VoteStatusUpdateRequest {
    @NotNull(message = "Vui lòng chọn trạng thái biểu quyết")
    private VoteStatus status;
}
