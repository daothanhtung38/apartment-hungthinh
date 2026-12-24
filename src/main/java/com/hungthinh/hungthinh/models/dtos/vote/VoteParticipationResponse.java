package com.hungthinh.hungthinh.models.dtos.vote;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record VoteParticipationResponse(boolean hasVoted, UUID apartmentId, String apartmentNumber,
        List<UUID> selectedOptionIds, String voteValue, LocalDateTime votedAt) { }
