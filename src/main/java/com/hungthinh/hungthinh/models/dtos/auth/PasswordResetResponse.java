package com.hungthinh.hungthinh.models.dtos.auth;
import java.time.Instant;
public record PasswordResetResponse(String token, Instant expiresAt) {}
