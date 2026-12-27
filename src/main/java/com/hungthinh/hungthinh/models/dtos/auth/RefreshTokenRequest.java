package com.hungthinh.hungthinh.models.dtos.auth;
import jakarta.validation.constraints.*;
public record RefreshTokenRequest(@NotBlank @Size(max=4096) String refreshToken) {}
