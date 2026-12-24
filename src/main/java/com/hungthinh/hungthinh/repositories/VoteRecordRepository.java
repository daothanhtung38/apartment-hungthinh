package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.VoteRecord;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoteRecordRepository extends JpaRepository<VoteRecord, UUID> {
    boolean existsByVoteId(UUID voteId);
    boolean existsByVoteIdAndVoterId(UUID voteId, UUID voterId);
    boolean existsByVoteIdAndApartmentId(UUID voteId, UUID apartmentId);
    long countByVoteId(UUID voteId);

    @EntityGraph(attributePaths = {"apartment", "selectedOption", "selectedOptions"})
    @Query("select distinct r from VoteRecord r where r.vote.id = :voteId and r.voter.id = :voterId")
    Optional<VoteRecord> findMyBallot(@Param("voteId") UUID voteId, @Param("voterId") UUID voterId);

    @Query("""
            select choice.id as optionId, count(r.id) as voteCount
            from VoteRecord r join r.selectedOptions choice
            where r.vote.id = :voteId and choice.vote.id = :voteId
            group by choice.id
            """)
    List<OptionCount> countOptions(@Param("voteId") UUID voteId);

    interface OptionCount {
        UUID getOptionId();
        Long getVoteCount();
    }
}
