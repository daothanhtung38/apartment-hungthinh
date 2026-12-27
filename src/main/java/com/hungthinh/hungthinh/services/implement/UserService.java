package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.redis.InvalidateCaches;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.UserMapper;
import com.hungthinh.hungthinh.models.dtos.user.*;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.global.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.repositories.*;
import com.hungthinh.hungthinh.services.interfaces.IUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class UserService implements IUserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final AccessPolicy access;

    @Override
    public ApiResult<PageResponse<UserGetsResponse>> searchUsers(String q, UserRole role, Pageable pageable) {
        access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
        String keyword = QuerySupport.text(q);
        Specification<User> spec = (root, query, cb) -> cb.and(
                keyword == null ? cb.conjunction() : cb.like(cb.lower(root.get("username")), keyword, '!'),
                role == null ? cb.conjunction() : cb.equal(root.get("role"), role));
        return ApiResult.success(PageResponse.from(userRepository.findAll(spec, QuerySupport.page(pageable,
                "id", "username", "role", "createTime", "lastModifiedTime")).map(userMapper::toResponse)), "Lấy danh sách tài khoản thành công");
    }
    @Override
    public ApiResult<UserGetsResponse> getUser(UUID id) {
        access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
        return ApiResult.success(userMapper.toResponse(find(id)), "Lấy thông tin tài khoản thành công");
    }
    @Override
    public ApiResult<List<UserGetsResponse>> getAllUser() {
        return ApiResult.success(searchUsers(null, null, PageRequest.of(0,100)).getData().content(), "Lấy danh sách tài khoản thành công");
    }
    @Override @Transactional
    public ApiResult<UUID> createUser(UserCreateRequest request) {
        User actor = access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
        UserRole role = role(request.getRole());
        if (actor.getRole() != UserRole.ADMIN && role != UserRole.RESIDENT) throw new AccessDeniedException("Chỉ ADMIN được tạo tài khoản nhân sự");
        String username = username(request.getUsername());
        AuthService.validatePassword(request.getPassword());
        if (userRepository.existsByUsername(username)) throw new UserMessageException("Tên đăng nhập đã tồn tại");
        User user = User.builder().username(username).password(passwordEncoder.encode(request.getPassword())).role(role).build();
        userRepository.saveAndFlush(user);
        return ApiResult.success(user.getId(), "Tạo tài khoản thành công");
    }
    @Override @Transactional
    @InvalidateCaches({"financial", "apartments"})
    public ApiResult<String> updateUser(UUID id, UserUpdateRequest request) {
        access.requireRoles(UserRole.ADMIN);
        User user = userRepository.lockById(id).orElseThrow(() -> new UserMessageException("Tài khoản không tồn tại"));
        String username = username(request.getUsername());
        if (!user.getUsername().equals(username) && userRepository.existsByUsername(username)) throw new UserMessageException("Tên đăng nhập đã tồn tại");
        user.setUsername(username);
        user.setRole(role(request.getRole()));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.saveAndFlush(user);
        return ApiResult.success(null, "Cập nhật tài khoản thành công; các phiên cũ đã hết hiệu lực");
    }
    @Override @Transactional
    @InvalidateCaches({"financial", "apartments"})
    public ApiResult<String> deleteUser(UUID id) {
        User actor = access.requireRoles(UserRole.ADMIN);
        if (actor.getId().equals(id)) throw new UserMessageException("Không được xóa tài khoản đang đăng nhập");
        userRepository.delete(find(id));
        userRepository.flush();
        return ApiResult.success(null, "Xóa tài khoản thành công");
    }
    private User find(UUID id) { return userRepository.findById(id).orElseThrow(() -> new UserMessageException("Tài khoản không tồn tại")); }
    private UserRole role(String value) {
        try { return UserRole.valueOf(value.trim().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException | NullPointerException ex) { throw new UserMessageException("Vai trò không hợp lệ"); }
    }
    private String username(String value) {
        if (value == null || !value.trim().matches("[A-Za-z0-9_.-]{4,50}")) throw new UserMessageException("Tên đăng nhập từ 4–50 ký tự chữ, số, dấu chấm, gạch dưới hoặc gạch ngang");
        return value.trim();
    }
}
