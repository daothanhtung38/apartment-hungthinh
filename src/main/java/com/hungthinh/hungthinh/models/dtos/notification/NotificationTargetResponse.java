package com.hungthinh.hungthinh.models.dtos.notification;

import java.util.UUID;

public record NotificationTargetResponse(UUID apartmentId, String apartmentNumber, String block, Integer floor) {
}
