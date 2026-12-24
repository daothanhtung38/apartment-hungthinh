package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.VoteOption;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VoteOptionRepository extends JpaRepository<VoteOption, UUID> {
    List<VoteOption> findByVoteIdOrderByDisplayOrderAscIdAsc(UUID voteId);
}
