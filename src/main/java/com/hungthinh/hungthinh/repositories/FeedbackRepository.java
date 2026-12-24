package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Feedback;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FeedbackRepository extends JpaRepository<Feedback, UUID> {
    @EntityGraph(attributePaths = {"resident", "apartment", "assignedTo"})
    @Query("select f from Feedback f where f.id = :id")
    Optional<Feedback> findWithDetailsById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Feedback f where f.id = :id")
    Optional<Feedback> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"resident", "apartment", "assignedTo"})
    @Query("""
            select f from Feedback f left join f.assignedTo assignee
            where (:apartmentNumber is null or f.apartment.apartmentNumber = :apartmentNumber)
              and (:category is null or f.category = :category)
              and (:status is null or f.status = :status)
              and (:residentId is null or f.resident.id = :residentId)
              and (:assignedToId is null or assignee.id = :assignedToId)
              and (:fromTime is null or f.createTime >= :fromTime)
              and (:untilTime is null or f.createTime < :untilTime)
            order by f.createTime desc, f.id
            """)
    List<Feedback> search(@Param("apartmentNumber") String apartmentNumber,
            @Param("category") String category, @Param("status") FeedbackStatus status,
            @Param("residentId") UUID residentId, @Param("assignedToId") UUID assignedToId,
            @Param("fromTime") LocalDateTime fromTime, @Param("untilTime") LocalDateTime untilTime);
}
