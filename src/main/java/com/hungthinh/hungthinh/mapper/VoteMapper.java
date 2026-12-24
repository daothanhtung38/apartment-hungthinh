package com.hungthinh.hungthinh.mapper;

import com.hungthinh.hungthinh.models.dtos.vote.VoteCreateRequest;
import com.hungthinh.hungthinh.models.dtos.vote.VoteGetResponse;
import com.hungthinh.hungthinh.models.entities.bases.Vote;
import org.mapstruct.*;

@Mapper(componentModel = "spring", builder = @Builder(disableBuilder = true), unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface VoteMapper {
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "lastModifiedTime", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "options", ignore = true)
    @Mapping(target = "voteRecords", ignore = true)
    @Mapping(target = "status", constant = "DRAFT")
    Vote toEntity(VoteCreateRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "lastModifiedTime", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "options", ignore = true)
    @Mapping(target = "voteRecords", ignore = true)
    @Mapping(target = "status", ignore = true)
    void updateDraft(VoteCreateRequest request, @MappingTarget Vote vote);

    @Mapping(target = "createdById", source = "createdBy.id")
    @Mapping(target = "createdByUsername", source = "createdBy.username")
    @Mapping(target = "voteTypeDisplay", expression = "java(vote.getVoteType().getDisplayName())")
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "statusDisplay", ignore = true)
    @Mapping(target = "votingOpen", ignore = true)
    @Mapping(target = "options", ignore = true)
    VoteGetResponse toResponse(Vote vote);
}
