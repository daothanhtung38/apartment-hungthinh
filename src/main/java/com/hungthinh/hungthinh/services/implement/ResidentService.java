package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.ResidentMapper;
import com.hungthinh.hungthinh.models.dtos.resident.ResidentCreateRequest;
import com.hungthinh.hungthinh.models.dtos.resident.ResidentAccountRequest;
import com.hungthinh.hungthinh.models.dtos.resident.ResidentGetResponse;
import com.hungthinh.hungthinh.models.dtos.resident.ResidentUpdateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Resident;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.entities.enums.RelationshipType;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.repositories.ApartmentRepository;
import com.hungthinh.hungthinh.repositories.ResidentRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.interfaces.IResidentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.models.global.PageResponse;
import com.hungthinh.hungthinh.repositories.QuerySupport;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ResidentService implements IResidentService {
    private final ResidentRepository residentRepository;
    private final ResidentMapper residentMapper;
    private final ApartmentRepository apartmentRepository;
    private final UserRepository userRepository;
    private final AccessPolicy access;

    @Override
    public ApiResult<ResidentGetResponse> getResident(UUID id) {
        Resident resident = residentRepository.findById(id).orElseThrow(() -> new UserMessageException("Cư dân không tồn tại"));
        access.apartmentRead(resident.getApartment(), UserRole.ADMIN, UserRole.MANAGER);
        return ApiResult.success(residentMapper.toResponse(resident), "Lấy chi tiết cư dân thành công");
    }

    @Override
    public ApiResult<PageResponse<ResidentGetResponse>> searchResidents(String q, UUID apartmentId, Pageable pageable) {
        User actor = access.requireRoles(UserRole.ADMIN, UserRole.MANAGER, UserRole.RESIDENT);
        if (apartmentId != null) {
            Apartment home = apartmentRepository.findById(apartmentId).orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
            access.apartmentRead(home, UserRole.ADMIN, UserRole.MANAGER);
        }
        String keyword = QuerySupport.text(q);
        Specification<Resident> spec = (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (actor.getRole() == UserRole.RESIDENT) predicates.add(QuerySupport.membership(root.get("apartment"), query, cb, actor.getId()));
            if (apartmentId != null) predicates.add(cb.equal(root.get("apartment").get("id"), apartmentId));
            if (keyword != null) predicates.add(cb.or(cb.like(cb.lower(root.get("fullName")), keyword, '!'),
                    cb.like(cb.lower(root.get("phone")), keyword, '!'), cb.like(cb.lower(root.get("email")), keyword, '!')));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return ApiResult.success(PageResponse.from(residentRepository.findAll(spec, QuerySupport.page(pageable,
                "id", "fullName", "dateOfBirth", "relationship", "createTime", "lastModifiedTime")).map(residentMapper::toResponse)), "Lấy danh sách cư dân thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> linkResidentAccount(UUID residentId, ResidentAccountRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Vui lòng đăng nhập");
        }
        User actor = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Tài khoản không hợp lệ"));
        if (actor.getRole() != UserRole.ADMIN && actor.getRole() != UserRole.MANAGER) {
            throw new AccessDeniedException("Chỉ BQL được liên kết tài khoản cư dân");
        }
        if (residentId == null || request == null) {
            throw new UserMessageException("Vui lòng cung cấp hồ sơ và tài khoản cư dân");
        }
        Resident resident = residentRepository.findById(residentId)
                .orElseThrow(() -> new UserMessageException("Hồ sơ cư dân không tồn tại"));
        User account = null;
        if (request.getUserId() != null) {
            account = userRepository.findById(request.getUserId())
                    .orElseThrow(() -> new UserMessageException("Tài khoản cư dân không tồn tại"));
            if (account.getRole() != UserRole.RESIDENT) {
                throw new UserMessageException("Chỉ liên kết tài khoản có vai trò RESIDENT");
            }
        }
        resident.setUser(account);
        residentRepository.saveAndFlush(resident);
        return ApiResult.success(null, "Cập nhật liên kết tài khoản cư dân thành công");
    }
    @Override
    public ApiResult<List<ResidentGetResponse>> getAllResident() {
        return ApiResult.success(searchResidents(null, null, PageRequest.of(0, 100)).getData().content(), "Lấy danh sách cư dân thành công");
    }

    @Override
    public ApiResult<List<ResidentGetResponse>> getResidentByApartmentId(UUID apartmentId) {
        Apartment home = apartmentRepository.findById(apartmentId).orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
        access.apartmentRead(home, UserRole.ADMIN, UserRole.MANAGER);
        List<Resident> residents = residentRepository.findByApartmentId(apartmentId);

        List<ResidentGetResponse> responses = residents.stream()
                .map(residentMapper::toResponse)
                .sorted(Comparator.comparing((ResidentGetResponse r) -> !RelationshipType.OWNER.getDisplayName().equals(r.getRelation()))
                        .thenComparing(ResidentGetResponse::getLastModifiedTime, Comparator.nullsLast(Comparator.reverseOrder()))) // thời gian mới nhất đầu tiên
                .toList();
        return ApiResult.success(responses, "Lấy danh sách resident theo id căn hộ thành công");
    }

    @Override
    @Transactional
    public ApiResult<UUID> createResident(UUID apartmentId, ResidentCreateRequest request) {
        access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
        Apartment apartment = apartmentRepository.findById(apartmentId)
                .orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));

        Resident newResident = residentMapper.toEntity(request);
        if (newResident.getRelationship() == null) {
            throw new UserMessageException("Quan hệ với chủ hộ không hợp lệ");
        }
        newResident.setApartment(apartment);
        residentRepository.save(newResident);
        return ApiResult.success(newResident.getId(), "Thêm mới resident thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> updateResident(UUID residentId, ResidentUpdateRequest request) {
        access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
        Resident resident = residentRepository.findById(residentId)
                .orElseThrow(() -> new UserMessageException("Cư dân không tồn tại"));
        residentMapper.updateResident(request, resident);
        residentRepository.save(resident);
        return ApiResult.success(null, "Cập nhật resident thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> deleteResident(UUID residentId) {
        access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
        Resident resident = residentRepository.findById(residentId)
                .orElseThrow(() -> new UserMessageException("Cư dân không tồn tại"));
        residentRepository.delete(resident);
        return ApiResult.success(null, "Xóa cư dân thành công");
    }
}
