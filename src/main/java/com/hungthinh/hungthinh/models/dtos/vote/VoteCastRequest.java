package com.hungthinh.hungthinh.models.dtos.vote;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VoteCastRequest {
    @NotNull(message = "Vui lòng chọn căn hộ đại diện bỏ phiếu")
    private UUID apartmentId;

    private UUID selectedOptionId;

    @Size(max = 50, message = "Tối đa 50 lựa chọn")
    private List<@NotNull(message = "ID phương án không được null") UUID> selectedOptionIds;

    @Size(max = 10, message = "Giá trị phiếu tối đa 10 ký tự")
    private String voteValue;
}
