package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.dtos.vote.*;
import com.hungthinh.hungthinh.models.entities.enums.VoteStatus;
import com.hungthinh.hungthinh.models.entities.enums.VoteType;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.services.interfaces.IVoteService;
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
@RequestMapping("/api/votes")
@Tag(name = "Resident Voting")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'RESIDENT')")
public class VoteController extends ApiBaseController {
    private final IVoteService voteService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "BQL tạo bản nháp biểu quyết và phương án")
    public ResponseEntity<ApiResult<UUID>> create(@Valid @RequestBody VoteCreateRequest request) {
        return executeApiResult(() -> voteService.createVote(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "BQL thay thế thông tin và phương án của bản nháp chưa có phiếu")
    public ResponseEntity<ApiResult<String>> update(@PathVariable("id") UUID id,
            @Valid @RequestBody VoteCreateRequest request) {
        return executeApiResult(() -> voteService.updateDraft(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "BQL xóa bản nháp chưa có phiếu")
    public ResponseEntity<ApiResult<String>> delete(@PathVariable("id") UUID id) {
        return executeApiResult(() -> voteService.deleteDraft(id));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Mở ACTIVE, đóng COMPLETED hoặc hủy CANCELLED; không mở lại cuộc đã đóng")
    public ResponseEntity<ApiResult<String>> status(@PathVariable("id") UUID id,
            @Valid @RequestBody VoteStatusUpdateRequest request) {
        return executeApiResult(() -> voteService.updateStatus(id, request));
    }

    @GetMapping
    @Operation(summary = "Lọc cuộc biểu quyết theo trạng thái và loại; cư dân không thấy bản nháp")
    public ResponseEntity<ApiResult<List<VoteGetResponse>>> list(
            @RequestParam(name = "status", required = false) VoteStatus status,
            @RequestParam(name = "voteType", required = false) VoteType voteType) {
        return executeApiResult(() -> voteService.getVotes(status, voteType));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem nội dung, phương án và thời gian bỏ phiếu")
    public ResponseEntity<ApiResult<VoteGetResponse>> get(@PathVariable("id") UUID id) {
        return executeApiResult(() -> voteService.getVote(id));
    }

    @PostMapping("/{id}/ballots")
    @PreAuthorize("hasRole('RESIDENT')")
    @Operation(summary = "Cư dân bỏ một phiếu; mỗi tài khoản và căn hộ chỉ bầu một lần")
    public ResponseEntity<ApiResult<UUID>> cast(@PathVariable("id") UUID id,
            @Valid @RequestBody VoteCastRequest request) {
        return executeApiResult(() -> voteService.castVote(id, request));
    }

    @GetMapping("/{id}/my-vote")
    @PreAuthorize("hasRole('RESIDENT')")
    @Operation(summary = "Cư dân xem trạng thái và lựa chọn của chính mình")
    public ResponseEntity<ApiResult<VoteParticipationResponse>> myVote(@PathVariable("id") UUID id) {
        return executeApiResult(() -> voteService.getMyVote(id));
    }

    @GetMapping("/{id}/results")
    @Operation(summary = "Thống kê số phiếu và tỷ lệ; cư dân xem sau khi hoàn thành")
    public ResponseEntity<ApiResult<VoteResultResponse>> results(@PathVariable("id") UUID id) {
        return executeApiResult(() -> voteService.getResults(id));
    }

    @GetMapping("/my-apartments")
    @PreAuthorize("hasRole('RESIDENT')")
    @Operation(summary = "Các căn hộ đang có quyền đại diện bỏ phiếu")
    public ResponseEntity<ApiResult<List<VoteApartmentResponse>>> apartments() {
        return executeApiResult(voteService::getMyApartments);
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
