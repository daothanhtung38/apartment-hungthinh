package com.hungthinh.hungthinh.services.interfaces;

import com.hungthinh.hungthinh.models.dtos.vote.*;
import com.hungthinh.hungthinh.models.entities.enums.VoteStatus;
import com.hungthinh.hungthinh.models.entities.enums.VoteType;
import com.hungthinh.hungthinh.models.global.ApiResult;

import java.util.List;
import java.util.UUID;

public interface IVoteService {
    ApiResult<UUID> createVote(VoteCreateRequest request);
    ApiResult<String> updateDraft(UUID id, VoteCreateRequest request);
    ApiResult<String> deleteDraft(UUID id);
    ApiResult<String> updateStatus(UUID id, VoteStatusUpdateRequest request);
    ApiResult<VoteGetResponse> getVote(UUID id);
    ApiResult<List<VoteGetResponse>> getVotes(VoteStatus status, VoteType voteType);
    ApiResult<UUID> castVote(UUID id, VoteCastRequest request);
    ApiResult<VoteParticipationResponse> getMyVote(UUID id);
    ApiResult<VoteResultResponse> getResults(UUID id);
    ApiResult<List<VoteApartmentResponse>> getMyApartments();
}
