package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.redis.InvalidateCaches;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.ApartmentMapper;
import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentCreateRequest;
import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentGetResponse;
import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentUpdateRequest;
import com.hungthinh.hungthinh.models.dtos.user.UserCreateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.repositories.ApartmentRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.interfaces.IApartmentService;
import com.hungthinh.hungthinh.services.interfaces.IUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.entities.bases.ApartmentOwnershipHistory;
import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentTransferRequest;
import com.hungthinh.hungthinh.models.global.PageResponse;
import com.hungthinh.hungthinh.repositories.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Objects;

import java.util.Comparator;
import java.util.IllformedLocaleException;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ApartmentService implements IApartmentService {
    private final ApartmentRepository apartmentRepository;
    private final ApartmentMapper apartmentmapper;
    private final IUserService userService;
    private final UserRepository userRepository;
    private final AccessPolicy access;
    private final ResidentRepository residents;
    private final ApartmentOwnershipHistoryRepository history;
    private final com.hungthinh.hungthinh.redis.RedisDataCache cache;

    @Override
    public ApiResult<PageResponse<ApartmentGetResponse>> searchApartments(String q, String block, Integer floor, ApartmentStarus status, Pageable pageable) {
        User actor = access.requireRoles(UserRole.ADMIN, UserRole.MANAGER, UserRole.RESIDENT);
        String keyword = QuerySupport.text(q);
        Specification<Apartment> spec = (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (actor.getRole() == UserRole.RESIDENT) predicates.add(QuerySupport.membership(root, query, cb, actor.getId()));
            if (keyword != null) predicates.add(cb.like(cb.lower(root.get("apartmentNumber")), keyword, '!'));
            if (block != null && !block.isBlank()) predicates.add(cb.equal(cb.lower(root.get("block")), block.trim().toLowerCase(java.util.Locale.ROOT)));
            if (floor != null) predicates.add(cb.equal(root.get("floor"), floor));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Pageable safePage = QuerySupport.page(pageable, "id", "apartmentNumber", "block", "floor", "area", "status", "createTime", "lastModifiedTime");
        java.util.function.Supplier<PageResponse<ApartmentGetResponse>> loader = () ->
                PageResponse.from(apartmentRepository.findAll(spec, safePage).map(apartmentmapper::toResponse));
        // Resident scopes are always queried live: cached membership must never grant access after transfer/unlink.
        var data = actor.getRole() == UserRole.RESIDENT ? loader.get()
                : cache.getOrLoad("apartments", cache.key(keyword, block == null ? null : block.trim().toLowerCase(java.util.Locale.ROOT),
                        floor, status, safePage.getPageNumber(), safePage.getPageSize(), safePage.getSort().toString()),
                        new tools.jackson.core.type.TypeReference<PageResponse<ApartmentGetResponse>>() {}, cache.apartmentTtl(), loader);
        return ApiResult.success(data, "Lấy danh sách căn hộ thành công");
    }

    @Override
    public ApiResult<ApartmentGetResponse> getApartment(UUID id) {
        Apartment home = apartmentRepository.findById(id).orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
        access.apartmentRead(home, UserRole.ADMIN, UserRole.MANAGER);
        return ApiResult.success(apartmentmapper.toResponse(home), "Lấy chi tiết căn hộ thành công");
    }

    @Override @Transactional
    @InvalidateCaches({"financial", "apartments"})
    public ApiResult<String> transfer(UUID id, ApartmentTransferRequest request) {
        User actor = access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
        Apartment home = apartmentRepository.lockById(id).orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
        User newOwner = userRepository.findById(request.newOwnerId()).orElseThrow(() -> new UserMessageException("Chủ sở hữu mới không tồn tại"));
        if (newOwner.getRole() != UserRole.RESIDENT) throw new UserMessageException("Chủ sở hữu phải có vai trò RESIDENT");
        User previous = home.getOwner();
        if (previous != null && Objects.equals(previous.getId(), newOwner.getId())) throw new UserMessageException("Tài khoản này đã là chủ sở hữu");
        var profiles = residents.findByApartmentId(id);
        for (var profile : profiles) {
            if (previous != null && profile.getUser() != null && Objects.equals(profile.getUser().getId(), previous.getId())) {
                profile.setUser(null);
                if (profile.getRelationship() == RelationshipType.OWNER) profile.setRelationship(RelationshipType.FORMER_OWNER);
            }
            if (profile.getUser() != null && Objects.equals(profile.getUser().getId(), newOwner.getId())) profile.setRelationship(RelationshipType.OWNER);
        }
        residents.saveAll(profiles);
        ApartmentOwnershipHistory entry = new ApartmentOwnershipHistory();
        entry.setApartment(home); entry.setPreviousOwner(previous); entry.setNewOwner(newOwner); entry.setChangedBy(actor);
        home.setOwner(newOwner);
        apartmentRepository.saveAndFlush(home);
        history.saveAndFlush(entry);
        return ApiResult.success(null, "Đã đổi chủ sở hữu và thu hồi liên kết cư trú của chủ cũ tại căn hộ này");
    }

    @Override
    public ApiResult<List<ApartmentGetResponse>> getApartments() {
        return ApiResult.success(searchApartments(null, null, null, null, PageRequest.of(0, 100)).getData().content(), "Lấy danh sách căn hộ thành công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"financial", "apartments"})
    public ApiResult<UUID> createApartments(ApartmentCreateRequest request) {
        access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
        if (apartmentRepository.existsByApartmentNumber(request.getApartmentNumber().trim())) throw new UserMessageException("Số căn hộ đã tồn tại");
        // tạo tài khoản RESIDENT
        UserCreateRequest userCreateRequest = UserCreateRequest.builder()
                .username(request.getUsername())
                .password(request.getPassword())
                .role("RESIDENT")
                .build();

        ApiResult<UUID> userResult = userService.createUser(userCreateRequest);

        // Lấy user vừa tạo
        User owner = userRepository.findById(userResult.getData())
                .orElseThrow(() -> new UserMessageException("User Not Found"));

        Apartment newApartment = apartmentmapper.toEntity(request);

        newApartment.setOwner(owner);
        apartmentRepository.save(newApartment);

        return ApiResult.success(newApartment.getId(), "Thêm mới apaerment thành công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"financial", "apartments"})
    public ApiResult<String> updateApartments(UUID apartmentId, ApartmentUpdateRequest request) {
        access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
        Apartment apartment = apartmentRepository.findById(apartmentId)
                .orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));

        apartmentRepository.findByApartmentNumber(request.getApartmentNumber().trim()).ifPresent(other -> {
            if (!other.getId().equals(apartmentId)) throw new UserMessageException("Số căn hộ đã tồn tại");
        });
        // mapper cập nhật entity
        apartmentmapper.updateEntityFromRequest(request, apartment);
        apartmentRepository.save(apartment);
        return ApiResult.success(null, "Cập nhật căn hộ thanh công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"financial", "apartments"})
    public ApiResult<String> deleteApartment(UUID apartmentId) {
        access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
        Apartment apartment = apartmentRepository.findById(apartmentId)
                .orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
        apartmentRepository.delete(apartment);
        return ApiResult.success(null, "Xóa căn hộ thành công");
    }
}
