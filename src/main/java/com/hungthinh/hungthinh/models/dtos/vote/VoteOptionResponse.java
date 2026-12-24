package com.hungthinh.hungthinh.models.dtos.vote;

import java.util.UUID;

public record VoteOptionResponse(UUID id, String optionText, Integer displayOrder, String voteValue) { }
