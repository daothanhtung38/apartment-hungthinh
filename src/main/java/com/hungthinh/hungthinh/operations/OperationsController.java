package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.controllers.ApiBaseController;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.global.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class OperationsController extends ApiBaseController {
  private final BookingService booking;
  private final DirectoryService directory;
  private final UtilityBillingService billing;
  private final FeedbackCollaborationService collaboration;
  private final ReconciliationService reconciliation;
  private final NotificationReadService reads;
  private final LiveUpdates live;
  private final PagedSearchService search;
  private final AccessPolicy access;
  private final EntityManager em;

  public record Choice(UUID id, String apartmentNumber, String invoiceNumber) {}

  @GetMapping("/operations/targets/{kind}")
  public ResponseEntity<?> targets(
      @PathVariable String kind, @RequestParam(defaultValue = "") String q, Pageable requested) {
    return executeApiResult(
        () -> {
          access.requireRoles(UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
          if (!Set.of("apartments", "invoices").contains(kind) || q.length() > 100)
            throw new com.hungthinh.hungthinh.exceptions.UserMessageException(
                "Danh mục không hợp lệ");
          String table = kind.equals("apartments") ? "Apartment" : "Invoice",
              field = kind.equals("apartments") ? "apartmentNumber" : "invoiceNumber";
          String pattern =
              "%" + q.toLowerCase(Locale.ROOT).replace("%", "\\%").replace("_", "\\_") + "%";
          var page =
              PageRequest.of(requested.getPageNumber(), Math.min(100, requested.getPageSize()));
          var rows =
              em.createQuery(
                      "select new"
                          + " com.hungthinh.hungthinh.operations.OperationsController$Choice(e.id,"
                          + (kind.equals("apartments")
                              ? "e.apartmentNumber,null"
                              : "null,e.invoiceNumber")
                          + ") from "
                          + table
                          + " e where lower(e."
                          + field
                          + ") like :q order by e."
                          + field,
                      Choice.class)
                  .setParameter("q", pattern)
                  .setFirstResult(Math.toIntExact(page.getOffset()))
                  .setMaxResults(page.getPageSize())
                  .getResultList();
          long count =
              em.createQuery(
                      "select count(e) from " + table + " e where lower(e." + field + ") like :q",
                      Long.class)
                  .setParameter("q", pattern)
                  .getSingleResult();
          return ApiResult.success(
              PageResponse.from(new PageImpl<>(rows, page, count)), "Danh sách lựa chọn");
        });
  }

  @GetMapping(value = "/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public SseEmitter live() {
    return live.subscribe();
  }

  @GetMapping(
      value = {"/devices", "/feedbacks", "/notifications", "/notifications/me", "/events"},
      params = "paged=true")
  public ResponseEntity<ApiResult<PageResponse<Object>>> search(
      @RequestParam Map<String, String> params,
      Pageable page,
      jakarta.servlet.http.HttpServletRequest request) {
    String path = request.getRequestURI();
    return executeApiResult(
        () ->
            ApiResult.success(
                search.search(path.substring(path.lastIndexOf('/') + 1), params, page),
                "Lấy danh sách thành công"));
  }

  @GetMapping("/operations/amenities")
  public ResponseEntity<?> amenities() {
    return executeApiResult(() -> ApiResult.success(booking.amenities(), "Danh sách tiện ích"));
  }

  @PostMapping("/operations/amenities")
  public ResponseEntity<?> amenity(@Valid @RequestBody BookingService.AmenityInput input) {
    return executeApiResult(
        () -> ApiResult.success(booking.createAmenity(input), "Đã tạo tiện ích"));
  }

  @PatchMapping("/operations/amenities/{id}")
  public ResponseEntity<?> active(@PathVariable UUID id, @RequestParam boolean active) {
    return executeApiResult(
        () -> {
          booking.active(id, active);
          return ApiResult.success(null, "Đã cập nhật");
        });
  }

  @GetMapping("/operations/bookings")
  public ResponseEntity<?> bookings(Pageable page) {
    return executeApiResult(() -> ApiResult.success(booking.bookings(page), "Danh sách đặt chỗ"));
  }

  @PostMapping("/operations/bookings")
  public ResponseEntity<?> hold(@Valid @RequestBody BookingService.HoldInput input) {
    return executeApiResult(() -> ApiResult.success(booking.hold(input), "Giữ chỗ trong 5 phút"));
  }

  @PostMapping("/operations/bookings/{id}/confirm")
  public ResponseEntity<?> confirm(@PathVariable UUID id) {
    return executeApiResult(
        () -> ApiResult.success(booking.transition(id, true), "Đã xác nhận đặt chỗ"));
  }

  @PostMapping("/operations/bookings/{id}/cancel")
  public ResponseEntity<?> cancel(@PathVariable UUID id) {
    return executeApiResult(
        () -> ApiResult.success(booking.transition(id, false), "Đã hủy đặt chỗ"));
  }

  @GetMapping("/operations/buildings")
  public ResponseEntity<?> buildings() {
    return executeApiResult(() -> ApiResult.success(directory.buildings(), "Danh sách tòa nhà"));
  }

  @PostMapping("/operations/buildings")
  public ResponseEntity<?> building(@Valid @RequestBody DirectoryService.BuildingInput input) {
    return executeApiResult(
        () -> ApiResult.success(directory.createBuilding(input), "Đã tạo tòa nhà"));
  }

  @GetMapping("/operations/blocks")
  public ResponseEntity<?> blocks() {
    return executeApiResult(() -> ApiResult.success(directory.blocks(), "Danh sách block"));
  }

  @PostMapping("/operations/blocks")
  public ResponseEntity<?> block(@Valid @RequestBody DirectoryService.BlockInput input) {
    return executeApiResult(() -> ApiResult.success(directory.createBlock(input), "Đã tạo block"));
  }

  public record BlockAssignment(@NotNull UUID blockId, UUID apartmentId, UUID deviceId) {}

  public record MaintenanceAllocation(
      @NotNull UUID maintenanceId,
      @NotNull UUID blockId,
      @NotBlank @Size(min = 5, max = 300) String reason) {}

  @PostMapping("/operations/maintenance-allocation")
  public ResponseEntity<?> allocate(@Valid @RequestBody MaintenanceAllocation input) {
    return executeApiResult(
        () -> {
          directory.allocateMaintenance(input.maintenanceId(), input.blockId(), input.reason());
          return ApiResult.success(null, "Đã phân bổ chi phí lịch sử");
        });
  }

  @PostMapping("/operations/blocks/assignment")
  public ResponseEntity<?> assign(@Valid @RequestBody BlockAssignment input) {
    return executeApiResult(
        () -> {
          directory.assignBlock(input.blockId(), input.apartmentId(), input.deviceId());
          return ApiResult.success(null, "Đã gán block");
        });
  }

  @GetMapping("/operations/block-expenses")
  public ResponseEntity<?> expenses(@RequestParam int year, @RequestParam int month) {
    return executeApiResult(
        () -> ApiResult.success(directory.expenses(year, month), "Chi phí bảo trì theo block"));
  }

  @GetMapping("/operations/tariffs")
  public ResponseEntity<?> tariffs() {
    return executeApiResult(() -> ApiResult.success(billing.tariffs(), "Danh sách đơn giá"));
  }

  @PostMapping("/operations/tariffs")
  public ResponseEntity<?> tariff(@Valid @RequestBody UtilityBillingService.TariffInput input) {
    return executeApiResult(() -> ApiResult.success(billing.tariff(input), "Đã lưu đơn giá"));
  }

  @GetMapping("/operations/readings")
  public ResponseEntity<?> readings(Pageable page) {
    return executeApiResult(() -> ApiResult.success(billing.readings(page), "Chỉ số điện nước"));
  }

  @PostMapping("/operations/readings")
  public ResponseEntity<?> reading(@Valid @RequestBody UtilityBillingService.ReadingInput input) {
    return executeApiResult(() -> ApiResult.success(billing.reading(input), "Đã lưu chỉ số"));
  }

  public record Generation(@NotNull UUID apartmentId, @NotNull LocalDate period) {}

  @PostMapping("/operations/generate-invoice")
  public ResponseEntity<?> generate(@Valid @RequestBody Generation input) {
    return executeApiResult(
        () ->
            ApiResult.success(
                billing.generate(input.apartmentId(), input.period()), "Hóa đơn đã sẵn sàng"));
  }

  @GetMapping("/invoices/{id}/export.xlsx")
  public ResponseEntity<byte[]> export(@PathVariable UUID id) {
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=invoice.xlsx")
        .contentType(
            MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .body(billing.export(id));
  }

  @GetMapping("/feedbacks/{id}/thread")
  public ResponseEntity<?> thread(@PathVariable UUID id) {
    return executeApiResult(() -> ApiResult.success(collaboration.thread(id), "Lịch sử phản ánh"));
  }

  @PostMapping("/feedbacks/{id}/comments")
  public ResponseEntity<?> comment(
      @PathVariable UUID id, @Valid @RequestBody FeedbackCollaborationService.CommentInput input) {
    return executeApiResult(
        () -> ApiResult.success(collaboration.comment(id, input), "Đã gửi trao đổi"));
  }

  @PatchMapping("/feedbacks/{id}/priority")
  public ResponseEntity<?> priority(
      @PathVariable UUID id, @Valid @RequestBody FeedbackCollaborationService.PolicyInput input) {
    return executeApiResult(
        () -> {
          collaboration.priority(id, input);
          return ApiResult.success(null, "Đã cập nhật SLA");
        });
  }

  @PostMapping(
      value = "/feedbacks/{id}/attachments",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<?> upload(@PathVariable UUID id, @RequestParam MultipartFile file) {
    return executeApiResult(() -> ApiResult.success(collaboration.upload(id, file), "Đã tải ảnh"));
  }

  @GetMapping("/feedback-attachments/{id}")
  public ResponseEntity<byte[]> download(@PathVariable UUID id) {
    var file = collaboration.download(id);
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + file.fileName())
        .header("X-Content-Type-Options", "nosniff")
        .contentType(MediaType.parseMediaType(file.contentType()))
        .body(file.bytes());
  }

  @GetMapping("/operations/sepay")
  public ResponseEntity<?> sepay(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) LocalDate fromDate,
      @RequestParam(required = false) LocalDate toDate,
      @RequestParam(required = false) String invoiceNumber,
      Pageable page) {
    return executeApiResult(
        () ->
            ApiResult.success(
                reconciliation.events(status, fromDate, toDate, invoiceNumber, page),
                "Nhật ký SePay"));
  }

  @PostMapping("/operations/sepay/{id}/resolve")
  public ResponseEntity<?> resolve(
      @PathVariable UUID id, @Valid @RequestBody ReconciliationService.Resolution input) {
    return executeApiResult(
        () -> {
          reconciliation.resolve(id, input);
          return ApiResult.success(null, "Đã xử lý đối soát");
        });
  }

  @GetMapping("/notifications/unread-count")
  public ResponseEntity<?> unread() {
    return executeApiResult(() -> ApiResult.success(reads.unread(), "Số chưa đọc"));
  }

  @GetMapping("/notifications/read-state")
  public ResponseEntity<?> states(@RequestParam List<UUID> ids) {
    return executeApiResult(() -> ApiResult.success(reads.states(ids), "Trạng thái đọc"));
  }

  @PatchMapping("/notifications/{id}/read")
  public ResponseEntity<?> read(@PathVariable UUID id) {
    return executeApiResult(
        () -> {
          reads.read(id);
          return ApiResult.success(null, "Đã đọc");
        });
  }

  @GetMapping("/operations/audit")
  public ResponseEntity<?> audit(
      @RequestParam(required = false) String actor,
      @RequestParam(required = false) String action,
      Pageable requested) {
    return executeApiResult(
        () -> {
          access.requireRoles(UserRole.ADMIN);
          var cb = em.getCriteriaBuilder();
          var q =
              (org.hibernate.query.criteria.JpaCriteriaQuery<AuditEntry>)
                  cb.createQuery(AuditEntry.class);
          var root = q.from(AuditEntry.class);
          var conditions = new ArrayList<jakarta.persistence.criteria.Predicate>();
          if (actor != null && !actor.isBlank())
            conditions.add(cb.equal(root.get("actor"), actor.trim()));
          if (action != null && !action.isBlank())
            conditions.add(cb.equal(root.get("action"), action.trim()));
          q.where(conditions.toArray(jakarta.persistence.criteria.Predicate[]::new));
          long count = em.createQuery(q.createCountQuery()).getSingleResult();
          q.orderBy(cb.desc(root.get("createTime")), cb.desc(root.get("id")));
          var page =
              PageRequest.of(requested.getPageNumber(), Math.min(100, requested.getPageSize()));
          var rows =
              em.createQuery(q)
                  .setFirstResult(Math.toIntExact(page.getOffset()))
                  .setMaxResults(page.getPageSize())
                  .getResultList();
          return ApiResult.success(
              PageResponse.from(new PageImpl<>(rows, page, count)), "Lịch sử thao tác");
        });
  }
}
