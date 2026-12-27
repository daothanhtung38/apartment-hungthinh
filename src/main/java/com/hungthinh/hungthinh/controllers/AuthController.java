package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.models.dtos.auth.LoginRequest;
import com.hungthinh.hungthinh.models.dtos.auth.RegisterRequest;
import com.hungthinh.hungthinh.models.dtos.auth.TokenResponse;
import com.hungthinh.hungthinh.services.implement.AuthService;
import com.hungthinh.hungthinh.services.interfaces.ITokenService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import com.hungthinh.hungthinh.models.dtos.auth.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController extends ApiBaseController {
    private final AuthenticationManager authenticationManager;
    private  final ITokenService tokenService;
    private final AuthService authService;

    @Override
    protected <T> ResponseEntity<ApiResult<T>> executeApiResult(java.util.function.Supplier<ApiResult<T>> supplier) {
        var response = super.executeApiResult(supplier);
        return ResponseEntity.status(response.getStatusCode()).headers(response.getHeaders())
                .cacheControl(org.springframework.http.CacheControl.noStore()).body(response.getBody());
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResult<TokenResponse>> login(@Valid @RequestBody LoginRequest loginRequest) {
        try {
            Authentication authentication =authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                        loginRequest.getUsername(),
                        loginRequest.getPassword()
                    )
            );

            UserDetails userDetails = (UserDetails)authentication.getPrincipal();
            TokenResponse tokens = tokenService.generateTokens(userDetails);

            return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(ApiResult.success(tokens, "Đăng nhập thành công"));
        } catch (BadCredentialsException exception) {
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResult.fail("Tên đăng nhập hoặc mật khẩu không chính xác"));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResult<String>> register(@Valid @RequestBody RegisterRequest request) {
        return executeApiResult(() -> authService.register(request));
    }

    @PostMapping("/refresh-token")
    public ResponseEntity<ApiResult<TokenResponse>> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return executeApiResult(() -> ApiResult.success(tokenService.refresh(request.refreshToken()), "Làm mới phiên thành công"));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResult<String>> logout(@RequestHeader("Authorization") String authorization) {
        return executeApiResult(() -> {
            if (!authorization.startsWith("Bearer ")) throw new BadCredentialsException("Token không hợp lệ");
            tokenService.logout(authorization.substring(7));
            return ApiResult.success(null, "Đăng xuất thành công");
        });
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResult<MeResponse>> me() { return executeApiResult(authService::me); }

    @PostMapping("/change-password")
    public ResponseEntity<ApiResult<String>> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        return executeApiResult(() -> authService.changePassword(request));
    }

    @PostMapping("/users/{id}/password-reset-token")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResult<PasswordResetResponse>> issueReset(@PathVariable("id") UUID id) {
        return executeApiResult(() -> authService.issuePasswordReset(id));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResult<String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return executeApiResult(() -> authService.resetPassword(request));
    }
}
