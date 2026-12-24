package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.dtos.event.EventCreateRequest;
import com.hungthinh.hungthinh.models.dtos.event.EventGetResponse;
import com.hungthinh.hungthinh.models.dtos.event.EventUpdateRequest;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.services.interfaces.IEventService;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/events")
@Tag(name = "Event Management")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'RESIDENT', 'TECHNICIAN', 'ACCOUNTANT')")
public class EventController extends ApiBaseController {
    private final IEventService eventService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "BQL tạo lịch sự kiện")
    public ResponseEntity<ApiResult<UUID>> create(@Valid @RequestBody EventCreateRequest request) {
        return executeApiResult(() -> eventService.createEvent(request));
    }

    @GetMapping
    @Operation(summary = "Lọc sự kiện giao với khoảng thời gian, quyền công khai và loại sự kiện",
            description = "Hai đầu khoảng thời gian được tính bao gồm. Ngoài ADMIN/MANAGER chỉ xem isPublic=true.")
    public ResponseEntity<ApiResult<List<EventGetResponse>>> list(
            @RequestParam(name = "fromTime", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromTime,
            @RequestParam(name = "toTime", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toTime,
            @RequestParam(name = "isPublic", required = false) Boolean isPublic,
            @RequestParam(name = "eventType", required = false) String eventType) {
        return executeApiResult(() -> eventService.getEvents(fromTime, toTime, isPublic, eventType));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết; sự kiện nội bộ chỉ dành cho ADMIN/MANAGER")
    public ResponseEntity<ApiResult<EventGetResponse>> get(@PathVariable("id") UUID id) {
        return executeApiResult(() -> eventService.getEvent(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "BQL thay thế thông tin sự kiện; bắt buộc chỉ rõ isPublic")
    public ResponseEntity<ApiResult<String>> update(@PathVariable("id") UUID id,
            @Valid @RequestBody EventUpdateRequest request) {
        return executeApiResult(() -> eventService.updateEvent(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "BQL xóa lịch sự kiện")
    public ResponseEntity<ApiResult<String>> delete(@PathVariable("id") UUID id) {
        return executeApiResult(() -> eventService.deleteEvent(id));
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
