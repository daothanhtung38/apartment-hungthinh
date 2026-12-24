package com.hungthinh.hungthinh.models.dtos.vote;

import com.hungthinh.hungthinh.models.entities.enums.VoteStatus;
import com.hungthinh.hungthinh.models.entities.enums.VoteType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VoteGetResponse {
    private UUID id;
    private String title;
    private String description;
    private LocalDateTime startDate;
    private LocalDateTime endDate;
    private VoteType voteType;
    private String voteTypeDisplay;
    private VoteStatus status;
    private String statusDisplay;
    private boolean votingOpen;
    private UUID createdById;
    private String createdByUsername;
    private List<VoteOptionResponse> options;
}
