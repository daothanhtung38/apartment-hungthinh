package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.NotificationMapper;
import com.hungthinh.hungthinh.models.dtos.notification.*;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Notification;
import com.hungthinh.hungthinh.models.entities.bases.NotificationRecipient;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.Priority;
import com.hungthinh.hungthinh.models.entities.enums.TargetType;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.repositories.ApartmentRepository;
import com.hungthinh.hungthinh.repositories.NotificationRecipientRepository;
import com.hungthinh.hungthinh.repositories.NotificationRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.interfaces.INotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationService implements INotificationService {
    private final NotificationRepository notificationRepository;
    private final NotificationRecipientRepository recipientRepository;
    private final ApartmentRepository apartmentRepository;
    private final UserRepository userRepository;
    private final NotificationMapper notificationMapper;
    private final Clock deviceClock;

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ApiResult<NotificationSendResponse> sendNotification(NotificationCreateRequest request) {
        User sender = requireManagement();
        if (request == null || request.getTargetType() == null) {
            throw new UserMessageException("Vui lòng chọn phạm vi gửi");
        }
        String title = requiredText(request.getTitle(), 200, "Vui lòng nhập tiêu đề tối đa 200 ký tự");
        String content = requiredText(request.getContent(), 10000, "Vui lòng nhập nội dung tối đa 10000 ký tự");
        ResolvedTarget target = resolveTarget(request);
        List<User> recipients = resolveRecipients(target);

        Notification notification = notificationMapper.toEntity(request);
        notification.setTitle(title);
        notification.setContent(content);
        notification.setSender(sender);
        notification.setTargetValue(target.value());
        notification.setTargetBlock(target.block());
        notification.setSendTime(LocalDateTime.now(deviceClock));
        notificationRepository.saveAndFlush(notification);

        List<NotificationRecipient> deliveries = recipients.stream()
                .map(resident -> NotificationRecipient.builder().notification(notification).resident(resident).build())
                .toList();
        recipientRepository.saveAll(deliveries);
        recipientRepository.flush();
        return ApiResult.success(new NotificationSendResponse(notification.getId(), notification.getSendTime(), deliveries.size()),
                "Gửi thông báo thành công");
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ApiResult<NotificationGetResponse> updateNotification(UUID id, NotificationCreateRequest request) {
        requireAdministrator();
        if (request == null || request.getTargetType() == null) throw new UserMessageException("Vui lòng chọn phạm vi gửi");
        String title = requiredText(request.getTitle(), 200, "Vui lòng nhập tiêu đề tối đa 200 ký tự");
        String content = requiredText(request.getContent(), 10000, "Vui lòng nhập nội dung tối đa 10000 ký tự");
        Notification notification = lockNotification(id);
        ResolvedTarget target = null;
        List<User> newRecipients = null;
        if (!sameScope(notification, request.getTargetType(), normalizeText(request.getTargetValue()), normalizeText(request.getTargetBlock()))) {
            target = resolveTarget(request);
            if (!sameScope(notification, request.getTargetType(), target.value(), target.block())) {
                // Validate the new audience before changing any stored notification or delivery.
                newRecipients = resolveRecipients(target);
            }
        }
        notification.setTitle(title);
        notification.setContent(content);
        notification.setPriority(request.getPriority() == null ? Priority.NORMAL : request.getPriority());
        if (target != null) {
            notification.setTargetType(request.getTargetType());
            notification.setTargetValue(target.value());
            notification.setTargetBlock(target.block());
        }
        // Original sender and sendTime remain unchanged when editing.
        notificationRepository.saveAndFlush(notification);
        NotificationGetResponse response = notificationMapper.toResponse(notification);
        if (newRecipients != null) {
            recipientRepository.deleteByNotificationId(id);
            recipientRepository.saveAll(newRecipients.stream()
                    .map(resident -> NotificationRecipient.builder().notification(notification).resident(resident).build())
                    .toList());
            recipientRepository.flush();
        }
        return ApiResult.success(response, "Cập nhật thông báo thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> deleteNotification(UUID id) {
        requireAdministrator();
        Notification notification = lockNotification(id);
        recipientRepository.deleteByNotificationId(id);
        notificationRepository.delete(notification);
        notificationRepository.flush();
        return ApiResult.success(null, "Xóa thông báo thành công");
    }

    private Notification lockNotification(UUID id) {
        if (id == null) throw new UserMessageException("Vui lòng chọn thông báo");
        return notificationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new UserMessageException("Thông báo không tồn tại"));
    }

    private boolean sameScope(Notification notification, TargetType type, String value, String block) {
        return notification.getTargetType() == type && equalScopeText(notification.getTargetValue(), value)
                && equalScopeText(notification.getTargetBlock(), block);
    }

    private boolean equalScopeText(String left, String right) {
        return Objects.equals(left, right) || left != null && right != null && left.equalsIgnoreCase(right);
    }

    private List<User> resolveRecipients(ResolvedTarget target) {
        if (target.apartments().isEmpty()) throw new UserMessageException("Không có căn hộ phù hợp với phạm vi gửi");
        List<UUID> apartmentIds = target.apartments().stream().map(Apartment::getId).distinct().toList();
        Map<UUID, User> recipients = new LinkedHashMap<>();
        for (User resident : userRepository.findResidentsInApartments(apartmentIds, UserRole.RESIDENT)) {
            if (resident.getRole() == UserRole.RESIDENT && resident.getId() != null) recipients.putIfAbsent(resident.getId(), resident);
        }
        if (recipients.isEmpty()) throw new UserMessageException("Không có tài khoản cư dân hợp lệ trong phạm vi gửi");
        return List.copyOf(recipients.values());
    }

    private void requireAdministrator() {
        if (currentUser().getRole() != UserRole.ADMIN) throw new AccessDeniedException("Chỉ ADMIN được chỉnh sửa hoặc xóa thông báo");
    }

    @Override
    public ApiResult<NotificationGetResponse> getNotification(UUID id) {
        User actor = currentUser();
        if (id == null) {
            throw new UserMessageException("Vui lòng chọn thông báo");
        }
        if (actor.getRole() == UserRole.RESIDENT
                && !recipientRepository.existsByNotificationIdAndResidentId(id, actor.getId())) {
            throw new AccessDeniedException("Thông báo không được gửi cho tài khoản này");
        }
        Notification notification = notificationRepository.findWithDetailsById(id)
                .orElseThrow(() -> new UserMessageException("Thông báo không tồn tại"));
        return ApiResult.success(notificationMapper.toResponse(notification), "Lấy chi tiết thông báo thành công");
    }

    @Override
    public ApiResult<List<NotificationGetResponse>> getNotifications(TargetType targetType, Priority priority,
            LocalDate fromDate, LocalDate toDate) {
        requireManagement();
        DateRange range = dateRange(fromDate, toDate);
        List<NotificationGetResponse> response = notificationRepository
                .search(targetType, priority, range.from(), range.until())
                .stream().map(notificationMapper::toResponse).toList();
        return ApiResult.success(response, "Lấy danh sách thông báo thành công");
    }

    @Override
    public ApiResult<List<NotificationGetResponse>> getMyNotifications(Priority priority, LocalDate fromDate, LocalDate toDate) {
        User resident = currentUser();
        if (resident.getRole() != UserRole.RESIDENT) {
            throw new AccessDeniedException("Chỉ cư dân được xem hộp thông báo cá nhân");
        }
        DateRange range = dateRange(fromDate, toDate);
        List<NotificationGetResponse> response = notificationRepository
                .findDeliveredTo(resident.getId(), priority, range.from(), range.until())
                .stream().map(notificationMapper::toResponse).toList();
        return ApiResult.success(response, "Lấy thông báo của cư dân thành công");
    }

    @Override
    public ApiResult<List<NotificationTargetResponse>> getTargets() {
        requireManagement();
        List<Apartment> apartments = new ArrayList<>(apartmentRepository.findAll());
        apartments.sort(Comparator.comparing(Apartment::getBlock, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Apartment::getFloor)
                .thenComparing(Apartment::getApartmentNumber));
        return ApiResult.success(apartments.stream().map(apartment -> new NotificationTargetResponse(
                apartment.getId(), apartment.getApartmentNumber(), apartment.getBlock(), apartment.getFloor())).toList(),
                "Lấy danh sách phạm vi gửi thành công");
    }

    private ResolvedTarget resolveTarget(NotificationCreateRequest request) {
        String value = normalizeText(request.getTargetValue());
        String block = normalizeText(request.getTargetBlock());
        if ((value != null && value.length() > 50) || (block != null && block.length() > 10)) {
            throw new UserMessageException("Giá trị phạm vi gửi hoặc block vượt quá độ dài cho phép");
        }
        if (block != null && request.getTargetType() != TargetType.FLOOR) {
            throw new UserMessageException("Chỉ dùng targetBlock khi gửi theo tầng");
        }
        return switch (request.getTargetType()) {
            case ALL -> {
                if (value != null) {
                    throw new UserMessageException("Phạm vi ALL không nhận targetValue");
                }
                yield new ResolvedTarget(null, null, apartmentRepository.findAll());
            }
            case BLOCK -> {
                value = requiredText(value, 10, "Vui lòng nhập block hợp lệ, tối đa 10 ký tự");
                yield new ResolvedTarget(value, null, apartmentRepository.findByBlockIgnoreCase(value));
            }
            case FLOOR -> {
                int floor;
                try {
                    floor = Integer.parseInt(value);
                } catch (NumberFormatException exception) {
                    throw new UserMessageException("targetValue phải là số tầng hợp lệ");
                }
                List<Apartment> apartments = block == null ? apartmentRepository.findByFloor(floor)
                        : apartmentRepository.findByFloorAndBlockIgnoreCase(floor, block);
                yield new ResolvedTarget(Integer.toString(floor), block, apartments);
            }
            case APARTMENT -> {
                UUID id;
                try {
                    id = UUID.fromString(value == null ? "" : value);
                } catch (IllegalArgumentException exception) {
                    throw new UserMessageException("targetValue phải là UUID căn hộ hợp lệ");
                }
                Apartment apartment = apartmentRepository.findById(id)
                        .orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
                yield new ResolvedTarget(id.toString(), null, List.of(apartment));
            }
        };
    }

    private DateRange dateRange(LocalDate fromDate, LocalDate toDate) {
        if ((fromDate != null && toDate != null && fromDate.isAfter(toDate)) || LocalDate.MAX.equals(toDate)) {
            throw new UserMessageException("Khoảng ngày lọc không hợp lệ");
        }
        return new DateRange(fromDate == null ? null : fromDate.atStartOfDay(),
                toDate == null ? null : toDate.plusDays(1).atStartOfDay());
    }

    private User requireManagement() {
        User user = currentUser();
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.MANAGER) {
            throw new AccessDeniedException("Chỉ ban quản lý được gửi và quản lý thông báo");
        }
        return user;
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Vui lòng đăng nhập");
        }
        User user = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Tài khoản không hợp lệ"));
        if (user.getId() == null || (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.MANAGER
                && user.getRole() != UserRole.RESIDENT)) {
            throw new AccessDeniedException("Không có quyền truy cập thông báo");
        }
        return user;
    }

    private String requiredText(String text, int max, String message) {
        String normalized = normalizeText(text);
        if (normalized == null || normalized.length() > max) {
            throw new UserMessageException(message);
        }
        return normalized;
    }

    private String normalizeText(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    private record ResolvedTarget(String value, String block, List<Apartment> apartments) { }
    private record DateRange(LocalDateTime from, LocalDateTime until) { }
}
