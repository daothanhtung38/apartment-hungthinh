package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.EventMapper;
import com.hungthinh.hungthinh.models.dtos.event.EventCreateRequest;
import com.hungthinh.hungthinh.models.dtos.event.EventGetResponse;
import com.hungthinh.hungthinh.models.dtos.event.EventUpdateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Event;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.repositories.EventRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.interfaces.IEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventService implements IEventService {
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final EventMapper eventMapper;

    @Override
    @Transactional
    public ApiResult<UUID> createEvent(EventCreateRequest request) {
        User creator = requireManagement();
        if (request == null) {
            throw new UserMessageException("Vui lòng cung cấp thông tin sự kiện");
        }
        Event event = eventMapper.toEntity(request);
        normalizeAndValidate(event);
        event.setCreatedBy(creator);
        eventRepository.saveAndFlush(event);
        return ApiResult.success(event.getId(), "Tạo sự kiện thành công");
    }

    @Override
    public ApiResult<EventGetResponse> getEvent(UUID id) {
        User actor = currentUser();
        requireId(id);
        Event event = eventRepository.findWithDetailsById(id)
                .orElseThrow(() -> new UserMessageException("Sự kiện không tồn tại"));
        if (!isManagement(actor) && !Boolean.TRUE.equals(event.getIsPublic())) {
            throw new AccessDeniedException("Không có quyền xem sự kiện nội bộ");
        }
        return ApiResult.success(eventMapper.toResponse(event), "Lấy thông tin sự kiện thành công");
    }

    @Override
    public ApiResult<List<EventGetResponse>> getEvents(LocalDateTime fromTime, LocalDateTime toTime,
            Boolean isPublic, String eventType) {
        User actor = currentUser();
        if (fromTime != null && toTime != null && fromTime.isAfter(toTime)) {
            throw new UserMessageException("Thời gian bắt đầu lọc không được sau thời gian kết thúc");
        }
        if (!isManagement(actor)) {
            if (Boolean.FALSE.equals(isPublic)) {
                throw new AccessDeniedException("Không có quyền xem sự kiện nội bộ");
            }
            isPublic = true;
        }
        String type = normalizeText(eventType);
        if (type != null && type.length() > 50) {
            throw new UserMessageException("Loại sự kiện tối đa 50 ký tự");
        }
        List<EventGetResponse> events = eventRepository.search(fromTime, toTime, isPublic, type)
                .stream().map(eventMapper::toResponse).toList();
        return ApiResult.success(events, "Lấy danh sách sự kiện thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> updateEvent(UUID id, EventUpdateRequest request) {
        requireManagement();
        if (request == null) {
            throw new UserMessageException("Vui lòng cung cấp thông tin sự kiện");
        }
        Event event = lockEvent(id);
        eventMapper.updateEntity(request, event);
        normalizeAndValidate(event);
        eventRepository.saveAndFlush(event);
        return ApiResult.success(null, "Cập nhật sự kiện thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> deleteEvent(UUID id) {
        requireManagement();
        Event event = lockEvent(id);
        eventRepository.delete(event);
        eventRepository.flush();
        return ApiResult.success(null, "Xóa sự kiện thành công");
    }

    private Event lockEvent(UUID id) {
        requireId(id);
        return eventRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new UserMessageException("Sự kiện không tồn tại"));
    }

    private void requireId(UUID id) {
        if (id == null) {
            throw new UserMessageException("Vui lòng chọn sự kiện");
        }
    }

    private void normalizeAndValidate(Event event) {
        event.setTitle(normalizeText(event.getTitle()));
        event.setDescription(normalizeText(event.getDescription()));
        event.setLocation(normalizeText(event.getLocation()));
        event.setEventType(normalizeText(event.getEventType()));
        if (event.getTitle() == null || event.getTitle().length() > 200) {
            throw new UserMessageException("Vui lòng nhập tiêu đề tối đa 200 ký tự");
        }
        if ((event.getDescription() != null && event.getDescription().length() > 10000)
                || (event.getLocation() != null && event.getLocation().length() > 200)
                || (event.getEventType() != null && event.getEventType().length() > 50)) {
            throw new UserMessageException("Mô tả, địa điểm hoặc loại sự kiện vượt quá độ dài cho phép");
        }
        if (event.getStartTime() == null) {
            throw new UserMessageException("Vui lòng chọn thời gian bắt đầu");
        }
        if (event.getEndTime() != null && event.getEndTime().isBefore(event.getStartTime())) {
            throw new UserMessageException("Thời gian kết thúc không được trước thời gian bắt đầu");
        }
        if (event.getIsPublic() == null) {
            throw new UserMessageException("Vui lòng chọn quyền công khai của sự kiện");
        }
    }

    private User requireManagement() {
        User actor = currentUser();
        if (!isManagement(actor)) {
            throw new AccessDeniedException("Chỉ ban quản lý được tạo, sửa hoặc xóa sự kiện");
        }
        return actor;
    }

    private boolean isManagement(User actor) {
        return actor.getRole() == UserRole.ADMIN || actor.getRole() == UserRole.MANAGER;
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Vui lòng đăng nhập");
        }
        User actor = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Tài khoản không hợp lệ"));
        if (actor.getRole() == null || actor.getId() == null) {
            throw new AccessDeniedException("Tài khoản không hợp lệ");
        }
        return actor;
    }

    private String normalizeText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
