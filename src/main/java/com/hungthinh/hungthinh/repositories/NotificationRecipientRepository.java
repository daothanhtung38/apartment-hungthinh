package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.NotificationRecipient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface NotificationRecipientRepository extends JpaRepository<NotificationRecipient, UUID> {
    boolean existsByNotificationIdAndResidentId(UUID notificationId, UUID residentId);

    // Bulk deletion must detach loaded deliveries before their parent is removed.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from NotificationRecipient r where r.notification.id = :notificationId")
    int deleteByNotificationId(@Param("notificationId") UUID notificationId);
}
