package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.models.dtos.auth.TokenResponse;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.security.*;
import com.hungthinh.hungthinh.repositories.*;
import com.hungthinh.hungthinh.services.interfaces.ITokenService;
import io.jsonwebtoken.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.util.*;

@Service
@RequiredArgsConstructor
public class TokenService implements ITokenService {
    private final JwtTokenProvider tokenProvider;
    private final AuthSessionRepository sessions;
    private final UserRepository users;
    private final Clock deviceClock;
    private final com.hungthinh.hungthinh.redis.RedisTokenStore redisTokens;

    @Override @Transactional
    public TokenResponse generateTokens(UserDetails details) {
        User found = users.findByUsername(details.getUsername()).orElseThrow(this::invalid);
        User user = users.lockById(found.getId()).orElseThrow(this::invalid);
        // A concurrent password change must not create a session for a stale password hash.
        if (!Objects.equals(details.getPassword(), user.getPassword())) throw invalid();
        AuthSession session = new AuthSession();
        session.setUser(user);
        session.setRefreshHash("");
        session.setExpiresAt(deviceClock.instant());
        sessions.saveAndFlush(session);
        return rotate(user, session);
    }

    @Override @Transactional
    public TokenResponse refresh(String token) {
        try {
            Claims claims = tokenProvider.parse(token);
            if (!"refresh".equals(claims.get("type"))) throw invalid();
            if (redisTokens.isBlacklisted(UUID.fromString(claims.get("sid", String.class)), claims.getId())) throw invalid();
            User user = users.lockById(UUID.fromString(claims.get("uid", String.class))).orElseThrow(this::invalid);
            AuthSession session = sessions.lockById(UUID.fromString(claims.get("sid", String.class))).orElseThrow(this::invalid);
            if (session.isRevoked() || !session.getExpiresAt().isAfter(deviceClock.instant())
                    || !session.getUser().getId().equals(user.getId()) || !user.getUsername().equals(claims.getSubject())
                    || !tokenProvider.matchesVersion(claims, user)
                    || !session.getRefreshHash().equals(TokenHashes.sha256(token))) throw invalid();
            return rotate(user, session);
        } catch (JwtException | IllegalArgumentException exception) { throw invalid(); }
    }

    @Override @Transactional
    public void logout(String token) {
        try {
            Claims claims = tokenProvider.parse(token);
            if (!"access".equals(claims.get("type"))) throw invalid();
            AuthSession session = sessions.lockById(UUID.fromString(claims.get("sid", String.class))).orElseThrow(this::invalid);
            if (!session.getUser().getId().toString().equals(claims.get("uid", String.class))) throw invalid();
            session.setRevoked(true);
            sessions.saveAndFlush(session);
            redisTokens.revokeAfterCommit(session.getId(), claims.getId(), claims.getExpiration().toInstant(), session.getExpiresAt());
        } catch (JwtException | IllegalArgumentException exception) { throw invalid(); }
    }

    private TokenResponse rotate(User user, AuthSession session) {
        String access = tokenProvider.generateToken(user, session.getId(), "access");
        String refresh = tokenProvider.generateToken(user, session.getId(), "refresh");
        session.setRefreshHash(TokenHashes.sha256(refresh));
        session.setExpiresAt(tokenProvider.extractExpiration(refresh).toInstant());
        sessions.saveAndFlush(session);
        redisTokens.rememberAfterCommit(session.getId(), session.getRefreshHash(), session.getExpiresAt());
        // Existing contract: expiresIn is the absolute Unix timestamp in milliseconds.
        return TokenResponse.builder().accessToken(access).refreshToken(refresh).tokenType("Bearer")
                .expiresIn(tokenProvider.extractExpiration(access).getTime()).build();
    }
    private BadCredentialsException invalid() { return new BadCredentialsException("Phiên đăng nhập không hợp lệ hoặc đã hết hạn"); }
}
