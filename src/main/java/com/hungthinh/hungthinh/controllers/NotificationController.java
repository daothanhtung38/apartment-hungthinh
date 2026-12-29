package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.dtos.notification.*;
import com.hungthinh.hungthinh.models.entities.enums.Priority;
import com.hungthinh.hungthinh.models.entities.enums.TargetType;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.services.interfaces.INotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/notifications")
@Tag(name = "Notifications")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'RESIDENT')")
public class NotificationController extends ApiBaseController {
    private final INotificationService notificationService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Gửi thông báo và lưu danh sách cư dân nhận tại thời điểm gửi")
    public ResponseEntity<ApiResult<NotificationSendResponse>> send(@Valid @RequestBody NotificationCreateRequest request) {
        return executeApiResult(() -> notificationService.sendNotification(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "ADMIN chỉnh sửa thông báo; đổi phạm vi sẽ cập nhật lại người nhận")
    public ResponseEntity<ApiResult<NotificationGetResponse>> update(@PathVariable("id") UUID id,
            @Valid @RequestBody NotificationCreateRequest request) {
        return executeApiResult(() -> notificationService.updateNotification(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "ADMIN xóa thông báo và các bản ghi người nhận trong cùng giao dịch")
    public ResponseEntity<ApiResult<String>> delete(@PathVariable("id") UUID id) {
        return executeApiResult(() -> notificationService.deleteNotification(id));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "BQL xem các thông báo đã gửi; ưu tiên URGENT, HIGH, NORMAL rồi mới nhất")
    public ResponseEntity<ApiResult<List<NotificationGetResponse>>> list(
            @RequestParam(name = "targetType", required = false) TargetType targetType,
            @RequestParam(name = "priority", required = false) Priority priority,
            @RequestParam(name = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return executeApiResult(() -> notificationService.getNotifications(targetType, priority, fromDate, toDate));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('RESIDENT')")
    @Operation(summary = "Cư dân xem thông báo đã được gửi cho chính mình")
    public ResponseEntity<ApiResult<List<NotificationGetResponse>>> inbox(
            @RequestParam(name = "priority", required = false) Priority priority,
            @RequestParam(name = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return executeApiResult(() -> notificationService.getMyNotifications(priority, fromDate, toDate));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết; cư dân bắt buộc thuộc danh sách người nhận")
    public ResponseEntity<ApiResult<NotificationGetResponse>> get(@PathVariable("id") UUID id) {
        return executeApiResult(() -> notificationService.getNotification(id));
    }

    @GetMapping("/targets")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "BQL lấy UUID căn hộ, block và tầng để chọn phạm vi gửi")
    public ResponseEntity<ApiResult<List<NotificationTargetResponse>>> targets() {
        return executeApiResult(notificationService::getTargets);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResult<Void>> handleValidation(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getDefaultMessage() == null
                        ? "Giá trị không hợp lệ: " + error.getField() : error.getDefaultMessage())
                .distinct().collect(Collectors.joining("; "));
        return ResponseEntity.badRequest().body(ApiResult.fail(message));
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
