package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Vote;
import com.hungthinh.hungthinh.models.entities.enums.VoteStatus;
import com.hungthinh.hungthinh.models.entities.enums.VoteType;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoteRepository extends JpaRepository<Vote, UUID>, JpaSpecificationExecutor<Vote> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vote v where v.id = :id")
    Optional<Vote> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"createdBy", "options"})
    @Query("select distinct v from Vote v where v.id = :id")
    Optional<Vote> findWithDetailsById(@Param("id") UUID id);

    @Override
    @EntityGraph(attributePaths = {"createdBy", "options"})
    List<Vote> findAll(Specification<Vote> specification, Sort sort);

    default List<Vote> search(VoteStatus status, VoteType voteType, boolean includeDrafts, LocalDateTime now) {
        Specification<Vote> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!includeDrafts) {
                predicates.add(builder.notEqual(root.get("status"), VoteStatus.DRAFT));
            }
            if (status == VoteStatus.ACTIVE) {
                predicates.add(builder.equal(root.get("status"), VoteStatus.ACTIVE));
                predicates.add(builder.greaterThan(root.get("endDate"), now));
            } else if (status == VoteStatus.COMPLETED) {
                predicates.add(builder.or(builder.equal(root.get("status"), VoteStatus.COMPLETED),
                        builder.and(builder.equal(root.get("status"), VoteStatus.ACTIVE),
                                builder.lessThanOrEqualTo(root.get("endDate"), now))));
            } else if (status != null) {
                predicates.add(builder.equal(root.get("status"), status));
            }
            if (voteType != null) {
                predicates.add(builder.equal(root.get("voteType"), voteType));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        return findAll(specification, Sort.by(Sort.Direction.DESC, "startDate", "id"));
    }
}
