package com.hungthinh.hungthinh.models.entities.bases;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Delivery snapshot: changing residence does not change previously delivered messages. */
@Entity
@Table(name = "notification_recipients",
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_resident",
                columnNames = {"notification_id", "resident_id"}),
        indexes = @Index(name = "idx_notification_recipient_resident", columnList = "resident_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationRecipient extends BaseEntity {
    @Column(name="read_at")
    private java.time.LocalDateTime readAt;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "notification_id", nullable = false)
    private Notification notification;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resident_id", nullable = false)
    private User resident;
}
