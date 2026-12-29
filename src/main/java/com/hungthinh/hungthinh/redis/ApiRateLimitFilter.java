package com.hungthinh.hungthinh.redis;

import com.hungthinh.hungthinh.models.security.UserPrincipal;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

@Component @RequiredArgsConstructor @Slf4j
public class ApiRateLimitFilter extends OncePerRequestFilter {
    private final DistributedRateLimiter limiter;
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = com.hungthinh.hungthinh.models.security.RequestPaths.applicationPath(request);
        if (!limiter.enabled() || !"POST".equals(request.getMethod())) { chain.doFilter(request, response); return; }
        boolean login = "/api/auth/login".equals(path);
        boolean feedback = "/api/feedbacks".equals(path) || "/api/feedbacks/".equals(path)
                || path.matches("/api/feedbacks/[0-9a-fA-F-]{36}/(comments|attachments)");
        var actor = SecurityContextHolder.getContext().getAuthentication();
        if (!login && (!feedback || actor == null || !actor.isAuthenticated() || actor instanceof AnonymousAuthenticationToken
                || actor.getAuthorities().stream().noneMatch(authority -> "ROLE_RESIDENT".equals(authority.getAuthority())))) {
            chain.doFilter(request, response); return;
        }
        DistributedRateLimiter.Decision decision;
        try {
            // RemoteAddr is provided by the server. Never read untrusted X-Forwarded-For here.
            String identity = !login && actor.getPrincipal() instanceof UserPrincipal principal
                    ? principal.getId().toString() : !login ? actor.getName() : request.getRemoteAddr();
            decision = login ? limiter.login(identity) : limiter.feedback(identity);
        } catch (RuntimeException unavailable) {
            log.warn("Distributed rate limiter unavailable; rejecting protected operation");
            response.setHeader("Retry-After", "5");
            reject(response, 503, "Dịch vụ kiểm soát tần suất tạm thời gián đoạn, vui lòng thử lại sau");
            return;
        }
        response.setHeader("X-Rate-Limit-Remaining", Long.toString(decision.remaining()));
        if (!decision.allowed()) {
            response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
            reject(response, 429, "Bạn gửi yêu cầu quá nhanh, vui lòng thử lại sau"); return;
        }
        chain.doFilter(request, response);
    }
    private void reject(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write("{\"status\":false,\"userMessage\":\"" + message + "\"}");
    }
}
