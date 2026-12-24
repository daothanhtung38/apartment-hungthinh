package com.hungthinh.hungthinh.models.dtos.notification;

import java.time.LocalDateTime;
import java.util.UUID;

public record NotificationSendResponse(UUID id, LocalDateTime sendTime, int recipientCount) {
}
