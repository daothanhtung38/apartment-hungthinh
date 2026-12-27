package com.hungthinh.hungthinh.models.dtos.auth;

import lombok.Data;

@Data
public class LoginRequest {
    @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=50)
    private String username;
    @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=72)
    private String password;
}
