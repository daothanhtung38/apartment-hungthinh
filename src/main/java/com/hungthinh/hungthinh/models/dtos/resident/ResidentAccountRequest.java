package com.hungthinh.hungthinh.models.dtos.resident;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** PUT replaces the account link; null removes it. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResidentAccountRequest {
    private UUID userId;
}
