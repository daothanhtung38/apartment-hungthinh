package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.dtos.device.DeviceAlertResponse;
import com.hungthinh.hungthinh.models.dtos.device.DeviceCreateRequest;
import com.hungthinh.hungthinh.models.dtos.device.DeviceGetResponse;
import com.hungthinh.hungthinh.models.dtos.device.DeviceUpdateRequest;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.services.interfaces.IDeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/devices")
@Tag(name = "Device Management")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'TECHNICIAN')")
public class DeviceController extends ApiBaseController {

    private final IDeviceService deviceService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Thêm thiết bị")
    public ResponseEntity<ApiResult<UUID>> createDevice(@Valid @RequestBody DeviceCreateRequest request) {
        return executeApiResult(() -> deviceService.createDevice(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem thông tin và tình trạng bảo hành, bảo trì thiết bị")
    public ResponseEntity<ApiResult<DeviceGetResponse>> getDeviceById(@PathVariable("id") UUID deviceId) {
        return executeApiResult(() -> deviceService.getDeviceById(deviceId));
    }

    @GetMapping
    @Operation(summary = "Lọc thiết bị theo loại, vị trí và trạng thái")
    public ResponseEntity<ApiResult<List<DeviceGetResponse>>> getDevices(
            @RequestParam(name = "deviceType", required = false) String deviceType,
            @RequestParam(name = "location", required = false) String location,
            @RequestParam(name = "status", required = false) DeviceStatus status) {
        return executeApiResult(() -> deviceService.getDevices(deviceType, location, status));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Thay thế thông tin có thể sửa; trường tùy chọn null sẽ xóa giá trị cũ")
    public ResponseEntity<ApiResult<String>> updateDevice(@PathVariable("id") UUID deviceId,
            @Valid @RequestBody DeviceUpdateRequest request) {
        return executeApiResult(() -> deviceService.updateDevice(deviceId, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Xóa thiết bị chưa có lịch sử bảo trì")
    public ResponseEntity<ApiResult<String>> deleteDevice(@PathVariable("id") UUID deviceId) {
        return executeApiResult(() -> deviceService.deleteDevice(deviceId));
    }

    @GetMapping("/alerts")
    @Operation(summary = "Cảnh báo thiết bị đã hoặc sắp hết bảo hành, đến hạn bảo trì",
            description = "Ngưỡng cảnh báo từ 0 đến 365 ngày. Bỏ qua thiết bị INACTIVE; "
                    + "cảnh báo bảo trì cũng bỏ qua thiết bị UNDER_MAINTENANCE.")
    public ResponseEntity<ApiResult<DeviceAlertResponse>> getDeviceAlerts(
            @RequestParam(name = "warrantyDays", defaultValue = "30") Integer warrantyDays,
            @RequestParam(name = "maintenanceDays", defaultValue = "7") Integer maintenanceDays) {
        return executeApiResult(() -> deviceService.getDeviceAlerts(warrantyDays, maintenanceDays));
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
