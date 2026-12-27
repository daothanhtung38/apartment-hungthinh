package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.dtos.user.UserCreateRequest;
import com.hungthinh.hungthinh.models.dtos.user.UserGetsResponse;
import com.hungthinh.hungthinh.models.dtos.user.UserUpdateRequest;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.services.interfaces.IUserService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/admin/users", "/api/users"})
@Tag(name = "User Management")
@RequiredArgsConstructor
public class UserController extends ApiBaseController {
    private final IUserService userService;

    @PreAuthorize("hasRole('MANAGER') or hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<ApiResult<com.hungthinh.hungthinh.models.global.PageResponse<UserGetsResponse>>> getAllUser(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) com.hungthinh.hungthinh.models.entities.enums.UserRole role,
            org.springframework.data.domain.Pageable pageable) {
        return executeApiResult(() -> userService.searchUsers(q, role, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public ResponseEntity<ApiResult<UserGetsResponse>> detail(@PathVariable("id") UUID id) {
        return executeApiResult(() -> userService.getUser(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping()
    public ResponseEntity<ApiResult<UUID>> createUser(@jakarta.validation.Valid @RequestBody UserCreateRequest request) {
        return executeApiResult(() -> userService.createUser(request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResult<String>> updateUser(@PathVariable("id") UUID userId, @jakarta.validation.Valid @RequestBody UserUpdateRequest request) {
        return executeApiResult(() -> userService.updateUser(userId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResult<String>> deleteUser(@PathVariable("id") UUID userId) {
        return executeApiResult(() -> userService.deleteUser(userId));
    }
}
