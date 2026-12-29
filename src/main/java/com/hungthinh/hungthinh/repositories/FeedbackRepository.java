package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Feedback;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;

public interface FeedbackRepository extends JpaRepository<Feedback, UUID>, JpaSpecificationExecutor<Feedback> {
    @EntityGraph(attributePaths = {"resident", "apartment", "assignedTo"})
    @Query("select f from Feedback f where f.id = :id")
    Optional<Feedback> findWithDetailsById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Feedback f where f.id = :id")
    Optional<Feedback> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"resident", "apartment", "assignedTo"})
    @Override
    List<Feedback> findAll(Specification<Feedback> specification, Sort sort);

    default List<Feedback> search(String apartmentNumber, String category, FeedbackStatus status,
            UUID residentId, UUID assignedToId, LocalDateTime fromTime, LocalDateTime untilTime) {
        Specification<Feedback> filters = (root, query, builder) -> {
            var predicates = new ArrayList<Predicate>();
            if (apartmentNumber != null) predicates.add(builder.equal(root.get("apartment").get("apartmentNumber"), apartmentNumber));
            if (category != null) predicates.add(builder.equal(root.get("category"), category));
            if (status != null) predicates.add(builder.equal(root.get("status"), status));
            if (residentId != null) predicates.add(builder.equal(root.get("resident").get("id"), residentId));
            if (assignedToId != null) predicates.add(builder.equal(root.get("assignedTo").get("id"), assignedToId));
            // PostgreSQL cannot infer timestamp types in ':value is null' checks.
            // Omit absent filters, keeping unassigned submissions visible to their author/BQL.
            if (fromTime != null) predicates.add(builder.greaterThanOrEqualTo(root.get("createTime"), fromTime));
            if (untilTime != null) predicates.add(builder.lessThan(root.get("createTime"), untilTime));
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        return findAll(filters, Sort.by(Sort.Order.desc("createTime"), Sort.Order.asc("id")));
    }
}
