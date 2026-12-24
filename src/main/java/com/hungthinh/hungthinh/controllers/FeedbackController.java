package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.dtos.feedback.*;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackCategory;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackStatus;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.services.interfaces.IFeedbackService;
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
@RequestMapping("/api/feedbacks")
@Tag(name = "Resident Feedback")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'RESIDENT', 'TECHNICIAN', 'ACCOUNTANT')")
public class FeedbackController extends ApiBaseController {
    private final IFeedbackService feedbackService;

    @PostMapping
    @PreAuthorize("hasRole('RESIDENT')")
    @Operation(summary = "Gửi phản ánh cho căn hộ đang cư trú")
    public ResponseEntity<ApiResult<UUID>> create(@Valid @RequestBody FeedbackCreateRequest request) {
        return executeApiResult(() -> feedbackService.createFeedback(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết phản ánh trong phạm vi được phép")
    public ResponseEntity<ApiResult<FeedbackGetResponse>> get(@PathVariable("id") UUID id) {
        return executeApiResult(() -> feedbackService.getFeedback(id));
    }

    @GetMapping
    @Operation(summary = "Lọc phản ánh; cư dân chỉ xem phản ánh của mình, nhân sự chỉ xem việc được giao")
    public ResponseEntity<ApiResult<List<FeedbackGetResponse>>> list(
            @RequestParam(name = "apartmentNumber", required = false) String apartmentNumber,
            @RequestParam(name = "category", required = false) FeedbackCategory category,
            @RequestParam(name = "status", required = false) FeedbackStatus status,
            @RequestParam(name = "residentId", required = false) UUID residentId,
            @RequestParam(name = "assignedToId", required = false) UUID assignedToId,
            @RequestParam(name = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return executeApiResult(() -> feedbackService.getFeedbacks(
                apartmentNumber, category, status, residentId, assignedToId, fromDate, toDate));
    }

    @PatchMapping("/{id}/assignment")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Phân công hoặc đổi nhân sự xử lý phản ánh chưa hoàn tất")
    public ResponseEntity<ApiResult<String>> assign(@PathVariable("id") UUID id,
            @Valid @RequestBody FeedbackAssignRequest request) {
        return executeApiResult(() -> feedbackService.assignFeedback(id, request));
    }

    @PatchMapping("/{id}/response")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'TECHNICIAN', 'ACCOUNTANT')")
    @Operation(summary = "BQL hoặc nhân sự được giao trả lời phản ánh chưa đóng")
    public ResponseEntity<ApiResult<String>> response(@PathVariable("id") UUID id,
            @Valid @RequestBody FeedbackResponseRequest request) {
        return executeApiResult(() -> feedbackService.updateResponse(id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Cập nhật trạng thái; cư dân chỉ được đóng phản ánh RESOLVED của mình")
    public ResponseEntity<ApiResult<String>> status(@PathVariable("id") UUID id,
            @Valid @RequestBody FeedbackStatusUpdateRequest request) {
        return executeApiResult(() -> feedbackService.updateStatus(id, request));
    }

    @GetMapping("/categories")
    @Operation(summary = "Danh mục phản ánh")
    public ResponseEntity<ApiResult<List<FeedbackCategoryResponse>>> categories() {
        return executeApiResult(feedbackService::getCategories);
    }

    @GetMapping("/assignees")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Danh sách nhân sự BQL có thể phân công")
    public ResponseEntity<ApiResult<List<FeedbackAssigneeResponse>>> assignees() {
        return executeApiResult(feedbackService::getAssignees);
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
