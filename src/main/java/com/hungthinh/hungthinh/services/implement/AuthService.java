package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.models.dtos.auth.RegisterRequest;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.interfaces.IAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import com.hungthinh.hungthinh.models.dtos.auth.*;
import com.hungthinh.hungthinh.models.dtos.vote.VoteApartmentResponse;
import com.hungthinh.hungthinh.models.entities.bases.PasswordResetToken;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.models.security.TokenHashes;
import com.hungthinh.hungthinh.repositories.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.authentication.BadCredentialsException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AuthService implements IAuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessPolicy access;
    private final ApartmentRepository apartments;
    private final AuthSessionRepository sessions;
    private final PasswordResetTokenRepository resets;
    private final Clock deviceClock;

    public ApiResult<MeResponse> me() {
        User user = access.currentUser();
        var homes = user.getRole() == UserRole.RESIDENT ? apartments.findVotingApartments(user.getId()).stream()
                .map(a -> new VoteApartmentResponse(a.getId(), a.getApartmentNumber(), a.getBlock(), a.getFloor())).toList()
                : List.<VoteApartmentResponse>of();
        return ApiResult.success(new MeResponse(user.getId(), user.getUsername(), user.getRole(), homes), "Lấy thông tin cá nhân thành công");
    }

    @Transactional
    public ApiResult<String> changePassword(ChangePasswordRequest request) {
        User actor = access.currentUser();
        User user = userRepository.lockById(actor.getId()).orElseThrow(() -> new BadCredentialsException("Tài khoản không hợp lệ"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new UserMessageException("Mật khẩu hiện tại không đúng");
        }
        setPassword(user, request.newPassword());
        return ApiResult.success(null, "Đổi mật khẩu thành công; vui lòng đăng nhập lại");
    }

    @Transactional
    public ApiResult<PasswordResetResponse> issuePasswordReset(UUID userId) {
        User admin = access.requireRoles(UserRole.ADMIN);
        User user = userRepository.lockById(userId).orElseThrow(() -> new UserMessageException("Tài khoản không tồn tại"));
        resets.invalidateAll(userId);
        String raw = TokenHashes.randomToken();
        PasswordResetToken token = new PasswordResetToken();
        token.setUser(user);
        token.setIssuedBy(admin);
        token.setTokenHash(TokenHashes.sha256(raw));
        token.setExpiresAt(deviceClock.instant().plus(15, ChronoUnit.MINUTES));
        resets.saveAndFlush(token);
        return ApiResult.success(new PasswordResetResponse(raw, token.getExpiresAt()), "Mã chỉ hiển thị lần này; chuyển riêng cho chủ tài khoản");
    }

    @Transactional
    public ApiResult<String> resetPassword(ResetPasswordRequest request) {
        String hash = TokenHashes.sha256(request.token());
        UUID userId = resets.findUserIdByTokenHash(hash).orElseThrow(this::invalidReset);
        // Always lock the account before its reset token, including issuance and password changes.
        User user = userRepository.lockById(userId).orElseThrow(this::invalidReset);
        var token = resets.lockByTokenHash(hash).orElseThrow(this::invalidReset);
        if (token.isUsed() || !token.getExpiresAt().isAfter(deviceClock.instant())) throw invalidReset();
        token.setUsed(true);
        resets.saveAndFlush(token);
        setPassword(user, request.newPassword());
        return ApiResult.success(null, "Đặt lại mật khẩu thành công; vui lòng đăng nhập lại");
    }

    private UserMessageException invalidReset() { return new UserMessageException("Mã khôi phục không hợp lệ hoặc đã hết hạn"); }

    private void setPassword(User user, String password) {
        validatePassword(password);
        if (passwordEncoder.matches(password, user.getPassword())) throw new UserMessageException("Mật khẩu mới phải khác mật khẩu hiện tại");
        user.setPassword(passwordEncoder.encode(password));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.saveAndFlush(user);
        sessions.revokeAll(user.getId());
        resets.invalidateAll(user.getId());
    }

    public static void validatePassword(String password) {
        if (password == null || password.length() < 8 || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new UserMessageException("Mật khẩu cần ít nhất 8 ký tự và tối đa 72 byte UTF-8");
        }
    }
    @Override
    public ApiResult<String> register(RegisterRequest request) {
        // kiểm tra user đã tồn tại chưa
        validatePassword(request.getPassword());
        if (request.getUsername() == null || !request.getUsername().trim().matches("[A-Za-z0-9_.-]{4,50}")) {
            throw new UserMessageException("Tên đăng nhập từ 4–50 ký tự chữ, số, dấu chấm, gạch dưới hoặc gạch ngang");
        }
        if ( userRepository.existsByUsername(request.getUsername().trim())) {
            throw new UserMessageException("Tên đăng nhập đã tồn tại");
        };

        User user =  User.builder()
                .username(request.getUsername().trim())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(UserRole.RESIDENT) // mặc định người đăng kí là cư dân
                .build();

        userRepository.save(user);

        return ApiResult.success(null
                , "Đăng kí tài khoản thành công" );
    }
}
