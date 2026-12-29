package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Notification;
import com.hungthinh.hungthinh.models.entities.enums.Priority;
import com.hungthinh.hungthinh.models.entities.enums.TargetType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Sort;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Objects;

public interface NotificationRepository extends JpaRepository<Notification, UUID>, JpaSpecificationExecutor<Notification> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.id = :id")
    Optional<Notification> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = "sender")
    @Query("select n from Notification n where n.id = :id")
    Optional<Notification> findWithDetailsById(@Param("id") UUID id);

    @EntityGraph(attributePaths = "sender")
    @Override
    List<Notification> findAll(Specification<Notification> specification, Sort sort);

    default List<Notification> search(TargetType targetType, Priority priority,
            LocalDateTime fromTime, LocalDateTime untilTime) {
        return findAll(filters(targetType, priority, fromTime, untilTime, null), Sort.unsorted());
    }

    default List<Notification> findDeliveredTo(UUID residentId, Priority priority,
            LocalDateTime fromTime, LocalDateTime untilTime) {
        Objects.requireNonNull(residentId, "Resident ID is required for a personal inbox");
        return findAll(filters(null, priority, fromTime, untilTime, residentId), Sort.unsorted());
    }

    private static Specification<Notification> filters(TargetType targetType, Priority priority,
            LocalDateTime fromTime, LocalDateTime untilTime, UUID residentId) {
        return (root, query, builder) -> {
            var predicates = new ArrayList<Predicate>();
            if (targetType != null) predicates.add(builder.equal(root.get("targetType"), targetType));
            if (priority != null) predicates.add(builder.equal(root.get("priority"), priority));
            // Omit absent timestamps instead of binding untyped null values on PostgreSQL.
            if (fromTime != null) predicates.add(builder.greaterThanOrEqualTo(root.get("sendTime"), fromTime));
            if (untilTime != null) predicates.add(builder.lessThan(root.get("sendTime"), untilTime));
            if (residentId != null) {
                var delivery = query.subquery(UUID.class);
                var recipient = delivery.from(com.hungthinh.hungthinh.models.entities.bases.NotificationRecipient.class);
                delivery.select(recipient.get("id")).where(
                        builder.equal(recipient.get("notification"), root),
                        builder.equal(recipient.get("resident").get("id"), residentId));
                predicates.add(builder.exists(delivery));
            }
            var rank = builder.<Integer>selectCase()
                    .when(builder.equal(root.get("priority"), Priority.URGENT), 0)
                    .when(builder.equal(root.get("priority"), Priority.HIGH), 1).otherwise(2);
            query.orderBy(builder.asc(rank), builder.desc(root.get("sendTime")), builder.asc(root.get("id")));
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
