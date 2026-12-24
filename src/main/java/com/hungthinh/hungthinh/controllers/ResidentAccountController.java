package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.dtos.resident.ResidentAccountRequest;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.services.interfaces.IResidentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/residents")
@Tag(name = "Resident Manager")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class ResidentAccountController extends ApiBaseController {
    private final IResidentService residentService;

    @PutMapping("/{id}/account")
    @Operation(summary = "BQL liên kết tài khoản RESIDENT với hồ sơ cư dân; userId null để bỏ liên kết")
    public ResponseEntity<ApiResult<String>> link(@PathVariable("id") UUID id,
            @RequestBody ResidentAccountRequest request) {
        return executeApiResult(() -> residentService.linkResidentAccount(id, request));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResult<Void>> handleUnreadableBody(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(ApiResult.fail("Nội dung yêu cầu không hợp lệ"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResult<Void>> handleInvalidParameter(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.badRequest().body(ApiResult.fail("Tham số không hợp lệ: " + exception.getName()));
    }
}
