package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.FeedbackMapper;
import com.hungthinh.hungthinh.models.dtos.feedback.*;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Feedback;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackCategory;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackStatus;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.repositories.ApartmentRepository;
import com.hungthinh.hungthinh.repositories.FeedbackRepository;
import com.hungthinh.hungthinh.repositories.ResidentRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.interfaces.IFeedbackService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedbackService implements IFeedbackService {
    private static final List<UserRole> STAFF_ROLES = List.of(
            UserRole.ADMIN, UserRole.MANAGER, UserRole.TECHNICIAN, UserRole.ACCOUNTANT);

    private final FeedbackRepository feedbackRepository;
    private final ApartmentRepository apartmentRepository;
    private final ResidentRepository residentRepository;
    private final UserRepository userRepository;
    private final FeedbackMapper feedbackMapper;

    @Override
    @Transactional
    public ApiResult<UUID> createFeedback(FeedbackCreateRequest request) {
        User actor = currentUser();
        if (actor.getRole() != UserRole.RESIDENT) {
            throw new AccessDeniedException("Chỉ cư dân được gửi phản ánh");
        }
        if (request == null || request.getCategory() == null) {
            throw new UserMessageException("Vui lòng chọn danh mục phản ánh");
        }
        String apartmentNumber = requiredText(request.getApartmentNumber(), 20, "Vui lòng chọn căn hộ");
        String title = requiredText(request.getTitle(), 200, "Vui lòng nhập tiêu đề tối đa 200 ký tự");
        String content = requiredText(request.getContent(), 5000, "Vui lòng nhập nội dung tối đa 5000 ký tự");
        Apartment apartment = apartmentRepository.findByApartmentNumber(apartmentNumber)
                .orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
        boolean owner = apartment.getOwner() != null
                && Objects.equals(apartment.getOwner().getId(), actor.getId());
        if (!owner && !residentRepository.existsByUserIdAndApartmentId(actor.getId(), apartment.getId())) {
            throw new AccessDeniedException("Chỉ được gửi phản ánh cho căn hộ đang cư trú");
        }
        Feedback feedback = feedbackMapper.toEntity(request);
        feedback.setTitle(title);
        feedback.setContent(content);
        feedback.setResident(actor);
        feedback.setApartment(apartment);
        feedbackRepository.saveAndFlush(feedback);
        return ApiResult.success(feedback.getId(), "Gửi phản ánh thành công");
    }

    @Override
    public ApiResult<FeedbackGetResponse> getFeedback(UUID id) {
        User actor = currentUser();
        requireId(id);
        Feedback feedback = feedbackRepository.findWithDetailsById(id)
                .orElseThrow(() -> new UserMessageException("Phản ánh không tồn tại"));
        requireReadable(actor, feedback);
        return ApiResult.success(feedbackMapper.toResponse(feedback), "Lấy chi tiết phản ánh thành công");
    }

    @Override
    public ApiResult<List<FeedbackGetResponse>> getFeedbacks(String apartmentNumber, FeedbackCategory category,
            FeedbackStatus status, UUID residentId, UUID assignedToId, LocalDate fromDate, LocalDate toDate) {
        User actor = currentUser();
        if ((fromDate != null && toDate != null && fromDate.isAfter(toDate))
                || LocalDate.MAX.equals(toDate)) {
            throw new UserMessageException("Khoảng ngày lọc không hợp lệ");
        }
        if (actor.getRole() == UserRole.RESIDENT) {
            if (residentId != null && !residentId.equals(actor.getId())) {
                throw new AccessDeniedException("Chỉ được xem phản ánh do mình gửi");
            }
            residentId = actor.getId();
        } else if (!isManagement(actor)) {
            if (assignedToId != null && !assignedToId.equals(actor.getId())) {
                throw new AccessDeniedException("Chỉ được xem phản ánh được phân công");
            }
            assignedToId = actor.getId();
        }
        List<FeedbackGetResponse> feedbacks = feedbackRepository.search(normalizeText(apartmentNumber),
                category == null ? null : category.name(), status, residentId, assignedToId,
                fromDate == null ? null : fromDate.atStartOfDay(),
                toDate == null ? null : toDate.plusDays(1).atStartOfDay())
                .stream().map(feedbackMapper::toResponse).toList();
        return ApiResult.success(feedbacks, "Lấy danh sách phản ánh thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> assignFeedback(UUID id, FeedbackAssignRequest request) {
        requireManagement(currentUser());
        if (request == null || request.getAssignedToId() == null) {
            throw new UserMessageException("Vui lòng chọn nhân sự xử lý");
        }
        Feedback feedback = lockFeedback(id);
        if (feedback.getStatus() != FeedbackStatus.PENDING && feedback.getStatus() != FeedbackStatus.IN_PROGRESS) {
            throw new UserMessageException("Chỉ phân công phản ánh đang chờ hoặc đang xử lý");
        }
        User assignee = userRepository.findById(request.getAssignedToId())
                .orElseThrow(() -> new UserMessageException("Nhân sự xử lý không tồn tại"));
        if (assignee.getRole() == null || !STAFF_ROLES.contains(assignee.getRole())) {
            throw new UserMessageException("Người xử lý phải là nhân sự của ban quản lý");
        }
        feedback.setAssignedTo(assignee);
        feedbackRepository.saveAndFlush(feedback);
        return ApiResult.success(null, "Phân công xử lý phản ánh thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> updateResponse(UUID id, FeedbackResponseRequest request) {
        User actor = currentUser();
        Feedback feedback = lockFeedback(id);
        requireHandler(actor, feedback);
        requireNotClosed(feedback);
        feedback.setResponse(requiredText(request == null ? null : request.getResponse(), 5000,
                "Vui lòng nhập nội dung trả lời tối đa 5000 ký tự"));
        feedbackRepository.saveAndFlush(feedback);
        return ApiResult.success(null, "Trả lời phản ánh thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> updateStatus(UUID id, FeedbackStatusUpdateRequest request) {
        User actor = currentUser();
        if (request == null || request.getStatus() == null) {
            throw new UserMessageException("Vui lòng chọn trạng thái phản ánh");
        }
        Feedback feedback = lockFeedback(id);
        FeedbackStatus previous = feedback.getStatus();
        FeedbackStatus next = request.getStatus();
        if (actor.getRole() == UserRole.RESIDENT) {
            requireReadable(actor, feedback);
            if (previous != FeedbackStatus.RESOLVED || next != FeedbackStatus.CLOSED || request.getResponse() != null) {
                throw new AccessDeniedException("Cư dân chỉ được xác nhận đóng phản ánh đã xử lý của mình");
            }
        } else {
            requireHandler(actor, feedback);
            if (next == FeedbackStatus.CLOSED && !isManagement(actor)) {
                throw new AccessDeniedException("Chỉ BQL hoặc người gửi được đóng phản ánh");
            }
        }
        requireNotClosed(feedback);
        boolean valid = previous == FeedbackStatus.PENDING && next == FeedbackStatus.IN_PROGRESS
                || previous == FeedbackStatus.IN_PROGRESS && next == FeedbackStatus.RESOLVED
                || previous == FeedbackStatus.RESOLVED && next == FeedbackStatus.CLOSED
                || previous == FeedbackStatus.PENDING && next == FeedbackStatus.CLOSED && isManagement(actor);
        if (!valid) {
            throw new UserMessageException("Chuyển trạng thái phản ánh không hợp lệ");
        }
        if (request.getResponse() != null) {
            feedback.setResponse(requiredText(request.getResponse(), 5000,
                    "Vui lòng nhập nội dung trả lời tối đa 5000 ký tự"));
        }
        if ((next == FeedbackStatus.IN_PROGRESS || next == FeedbackStatus.RESOLVED)
                && (feedback.getAssignedTo() == null || feedback.getAssignedTo().getRole() == null
                    || !STAFF_ROLES.contains(feedback.getAssignedTo().getRole()))) {
            throw new UserMessageException("Cần phân công nhân sự hợp lệ trước khi xử lý");
        }
        if (next == FeedbackStatus.RESOLVED || next == FeedbackStatus.CLOSED && previous == FeedbackStatus.PENDING) {
            requiredText(feedback.getResponse(), 5000, "Cần có nội dung trả lời trước khi hoàn tất hoặc từ chối phản ánh");
        }
        feedback.setStatus(next);
        feedbackRepository.saveAndFlush(feedback);
        return ApiResult.success(null, "Cập nhật trạng thái phản ánh thành công");
    }

    @Override
    public ApiResult<List<FeedbackCategoryResponse>> getCategories() {
        currentUser();
        return ApiResult.success(Arrays.stream(FeedbackCategory.values())
                .map(value -> new FeedbackCategoryResponse(value, value.getDisplayName())).toList(),
                "Lấy danh mục phản ánh thành công");
    }

    @Override
    public ApiResult<List<FeedbackAssigneeResponse>> getAssignees() {
        requireManagement(currentUser());
        return ApiResult.success(userRepository.findByRoleInOrderByUsernameAsc(STAFF_ROLES).stream()
                .map(user -> new FeedbackAssigneeResponse(user.getId(), user.getUsername(), user.getRole())).toList(),
                "Lấy danh sách nhân sự xử lý thành công");
    }

    private Feedback lockFeedback(UUID id) {
        requireId(id);
        return feedbackRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new UserMessageException("Phản ánh không tồn tại"));
    }

    private void requireId(UUID id) {
        if (id == null) {
            throw new UserMessageException("Vui lòng chọn phản ánh");
        }
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Vui lòng đăng nhập");
        }
        User user = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Tài khoản không hợp lệ"));
        if (user.getRole() == null || user.getId() == null) {
            throw new AccessDeniedException("Tài khoản không có vai trò hợp lệ");
        }
        return user;
    }

    private boolean isManagement(User user) {
        return user.getRole() == UserRole.ADMIN || user.getRole() == UserRole.MANAGER;
    }

    private void requireManagement(User user) {
        if (!isManagement(user)) {
            throw new AccessDeniedException("Chỉ ban quản lý được phân công xử lý phản ánh");
        }
    }

    private void requireReadable(User actor, Feedback feedback) {
        if (isManagement(actor)) {
            return;
        }
        if (actor.getRole() == UserRole.RESIDENT) {
            if (!Objects.equals(actor.getId(), feedback.getResident().getId())) {
                throw new AccessDeniedException("Chỉ được xem phản ánh do mình gửi");
            }
        } else if (feedback.getAssignedTo() == null || !Objects.equals(actor.getId(), feedback.getAssignedTo().getId())) {
            throw new AccessDeniedException("Chỉ được xem phản ánh được phân công");
        }
    }

    private void requireHandler(User actor, Feedback feedback) {
        if (actor.getRole() == UserRole.RESIDENT) {
            throw new AccessDeniedException("Cư dân không được sửa nội dung xử lý");
        }
        requireReadable(actor, feedback);
    }

    private void requireNotClosed(Feedback feedback) {
        if (feedback.getStatus() == FeedbackStatus.CLOSED) {
            throw new UserMessageException("Phản ánh đã đóng, không thể thay đổi");
        }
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
}
