package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportRequest;
import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportResponse;
import com.hungthinh.hungthinh.models.dtos.financial.OutstandingReportResponse;
import com.hungthinh.hungthinh.models.dtos.financial.YearlyFinancialReportResponse;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.services.interfaces.IFinancialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin-accountant/financial")
@Tag(name = "Financial Reports")
@PreAuthorize("hasAnyRole('ADMIN', 'ACCOUNTANT')")
public class FinancialController extends ApiBaseController {

    private final IFinancialService financialService;

    @PostMapping("/monthly")
    @Operation(summary = "Báo cáo tài chính tháng",
            description = "Tổng phí theo kỳ hóa đơn và công nợ hiện tại. "
                    + "Chi phí, lợi nhuận chưa xác định khi lọc theo block.")
    public ResponseEntity<ApiResult<FinancialReportResponse>> generateFinancialReport(
            @Valid @RequestBody FinancialReportRequest request) {
        return executeApiResult(() -> financialService.generateFinancialReport(request));
    }

    @GetMapping("/outstanding")
    @Operation(summary = "Báo cáo công nợ của tất cả kỳ hóa đơn")
    public ResponseEntity<ApiResult<OutstandingReportResponse>> getOutstandingReport(
            @Parameter(description = "Block cần lọc; bỏ trống để lấy toàn chung cư")
            @RequestParam(name = "block", required = false) String block) {
        return executeApiResult(() -> financialService.getOutstandingReport(block));
    }

    @GetMapping("/yearly")
    @Operation(summary = "Báo cáo tài chính năm, gồm đủ 12 tháng")
    public ResponseEntity<ApiResult<YearlyFinancialReportResponse>> getYearlyFinancialReport(
            @Parameter(description = "Năm từ 2020 đến 9999")
            @RequestParam(name = "year") Integer year,
            @Parameter(description = "Block cần lọc; bỏ trống để lấy toàn chung cư")
            @RequestParam(name = "block", required = false) String block) {
        return executeApiResult(() -> financialService.getYearlyFinancialReport(year, block));
    }

    // Keep request errors as HTTP 400 even though the application's global
    // fallback exception handler maps otherwise unhandled exceptions to 500.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResult<Void>> handleValidation(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getDefaultMessage() == null
                        ? "Giá trị không hợp lệ: " + error.getField() : error.getDefaultMessage())
                .distinct()
                .collect(Collectors.joining("; "));
        return ResponseEntity.badRequest().body(ApiResult.fail(message));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResult<Void>> handleUnreadableBody(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(ApiResult.fail("Nội dung yêu cầu không hợp lệ"));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResult<Void>> handleMissingParameter(MissingServletRequestParameterException exception) {
        return ResponseEntity.badRequest().body(
                ApiResult.fail("Vui lòng cung cấp tham số: " + exception.getParameterName()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResult<Void>> handleInvalidParameter(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.badRequest().body(
                ApiResult.fail("Tham số không hợp lệ: " + exception.getName()));
    }
}
