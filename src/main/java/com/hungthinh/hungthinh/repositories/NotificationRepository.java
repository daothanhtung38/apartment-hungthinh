package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Notification;
import com.hungthinh.hungthinh.models.entities.enums.Priority;
import com.hungthinh.hungthinh.models.entities.enums.TargetType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    String PRIORITY_ORDER = """
            order by case
                when n.priority = com.hungthinh.hungthinh.models.entities.enums.Priority.URGENT then 0
                when n.priority = com.hungthinh.hungthinh.models.entities.enums.Priority.HIGH then 1
                else 2 end, n.sendTime desc, n.id
            """;

    @EntityGraph(attributePaths = "sender")
    @Query("select n from Notification n where n.id = :id")
    Optional<Notification> findWithDetailsById(@Param("id") UUID id);

    @EntityGraph(attributePaths = "sender")
    @Query("""
            select n from Notification n
            where (:targetType is null or n.targetType = :targetType)
              and (:priority is null or n.priority = :priority)
              and (:fromTime is null or n.sendTime >= :fromTime)
              and (:untilTime is null or n.sendTime < :untilTime)
            """ + PRIORITY_ORDER)
    List<Notification> search(@Param("targetType") TargetType targetType, @Param("priority") Priority priority,
            @Param("fromTime") LocalDateTime fromTime, @Param("untilTime") LocalDateTime untilTime);

    @EntityGraph(attributePaths = "sender")
    @Query("""
            select n from Notification n
            where exists (select r.id from NotificationRecipient r
                          where r.notification = n and r.resident.id = :residentId)
              and (:priority is null or n.priority = :priority)
              and (:fromTime is null or n.sendTime >= :fromTime)
              and (:untilTime is null or n.sendTime < :untilTime)
            """ + PRIORITY_ORDER)
    List<Notification> findDeliveredTo(@Param("residentId") UUID residentId, @Param("priority") Priority priority,
            @Param("fromTime") LocalDateTime fromTime, @Param("untilTime") LocalDateTime untilTime);
}
