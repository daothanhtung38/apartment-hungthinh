package com.hungthinh.hungthinh.models.dtos.vote;

import com.hungthinh.hungthinh.models.entities.enums.VoteStatus;
import com.hungthinh.hungthinh.models.entities.enums.VoteType;

import java.util.List;
import java.util.UUID;

public record VoteResultResponse(UUID id, String title, VoteType voteType, VoteStatus status,
        long totalBallots, long totalSelections, List<VoteOptionResultResponse> options) { }
