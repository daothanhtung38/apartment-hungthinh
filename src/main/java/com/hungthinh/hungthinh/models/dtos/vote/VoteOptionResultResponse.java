package com.hungthinh.hungthinh.models.dtos.vote;

import java.math.BigDecimal;
import java.util.UUID;

public record VoteOptionResultResponse(UUID id, String optionText, Integer displayOrder, String voteValue,
        long voteCount, BigDecimal percentage) { }
