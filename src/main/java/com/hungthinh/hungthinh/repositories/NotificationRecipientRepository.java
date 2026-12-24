package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.NotificationRecipient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface NotificationRecipientRepository extends JpaRepository<NotificationRecipient, UUID> {
    boolean existsByNotificationIdAndResidentId(UUID notificationId, UUID residentId);
}
