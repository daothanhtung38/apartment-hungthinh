package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.dtos.maintenance.*;
import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.services.interfaces.IMaintenanceService;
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
@RequestMapping("/api/maintenances")
@Tag(name = "Maintenance Management")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'TECHNICIAN')")
public class MaintenanceController extends ApiBaseController {

    private final IMaintenanceService maintenanceService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Lập lịch bảo trì thiết bị")
    public ResponseEntity<ApiResult<UUID>> create(@Valid @RequestBody MaintenanceCreateRequest request) {
        return executeApiResult(() -> maintenanceService.createMaintenance(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết bảo trì; kỹ thuật viên chỉ xem công việc được giao")
    public ResponseEntity<ApiResult<MaintenanceGetResponse>> get(@PathVariable("id") UUID id) {
        return executeApiResult(() -> maintenanceService.getMaintenance(id));
    }

    @GetMapping
    @Operation(summary = "Lọc lịch bảo trì; kỹ thuật viên luôn được lọc theo chính mình")
    public ResponseEntity<ApiResult<List<MaintenanceGetResponse>>> list(
            @RequestParam(name = "deviceId", required = false) UUID deviceId,
            @RequestParam(name = "technicianId", required = false) UUID technicianId,
            @RequestParam(name = "status", required = false) MaintenanceStatus status,
            @RequestParam(name = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return executeApiResult(() -> maintenanceService.getMaintenances(
                deviceId, technicianId, status, fromDate, toDate));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Thay thế thông tin lịch SCHEDULED; technicianId null để bỏ phân công")
    public ResponseEntity<ApiResult<String>> update(@PathVariable("id") UUID id,
            @Valid @RequestBody MaintenanceUpdateRequest request) {
        return executeApiResult(() -> maintenanceService.updateMaintenance(id, request));
    }

    @PatchMapping("/{id}/assignment")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Phân công hoặc đổi kỹ thuật viên cho công việc chưa đóng")
    public ResponseEntity<ApiResult<String>> assign(@PathVariable("id") UUID id,
            @Valid @RequestBody MaintenanceAssignRequest request) {
        return executeApiResult(() -> maintenanceService.assignTechnician(id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Cập nhật tiến độ; COMPLETED bắt buộc có chi phí, có thể bằng 0",
            description = "SCHEDULED → IN_PROGRESS → COMPLETED. Quản lý có thể hủy công việc chưa đóng. "
                    + "Ngày hoàn thành mặc định là hôm nay; công việc đã đóng không được mở lại.")
    public ResponseEntity<ApiResult<String>> progress(@PathVariable("id") UUID id,
            @Valid @RequestBody MaintenanceStatusUpdateRequest request) {
        return executeApiResult(() -> maintenanceService.updateStatus(id, request));
    }

    @PatchMapping("/{id}/cost")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Cập nhật chi phí thực tế; chi phí COMPLETED được tổng hợp vào Financial")
    public ResponseEntity<ApiResult<String>> cost(@PathVariable("id") UUID id,
            @Valid @RequestBody MaintenanceCostUpdateRequest request) {
        return executeApiResult(() -> maintenanceService.updateCost(id, request));
    }

    @GetMapping("/technicians")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Danh sách tài khoản TECHNICIAN để phân công")
    public ResponseEntity<ApiResult<List<MaintenanceTechnicianResponse>>> technicians() {
        return executeApiResult(maintenanceService::getTechnicians);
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
