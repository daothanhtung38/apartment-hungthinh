package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Event;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event> {
    @EntityGraph(attributePaths = "createdBy")
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findWithDetailsById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") UUID id);

    @Override
    @EntityGraph(attributePaths = "createdBy")
    List<Event> findAll(Specification<Event> specification, Sort sort);

    default List<Event> search(LocalDateTime fromTime, LocalDateTime toTime, Boolean isPublic, String eventType) {
        // Omit absent filters instead of binding null timestamps to IS NULL predicates.
        Specification<Event> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (fromTime != null) {
                predicates.add(builder.greaterThanOrEqualTo(
                        builder.coalesce(root.<LocalDateTime>get("endTime"), root.<LocalDateTime>get("startTime")), fromTime));
            }
            if (toTime != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("startTime"), toTime));
            }
            if (isPublic != null) {
                predicates.add(builder.equal(root.get("isPublic"), isPublic));
            }
            if (eventType != null) {
                predicates.add(builder.equal(builder.lower(root.get("eventType")), builder.lower(builder.literal(eventType))));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        return findAll(specification, Sort.by(Sort.Direction.ASC, "startTime", "id"));
    }
}
