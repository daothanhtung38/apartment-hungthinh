package com.hungthinh.hungthinh.models.security;

import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.repositories.*;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.*;
import java.util.function.Function;

@Component
@RequiredArgsConstructor
public class JwtTokenProvider {
    private final AuthSessionRepository sessions;
    private final UserRepository users;
    private final Clock deviceClock;
    private final com.hungthinh.hungthinh.redis.RedisTokenStore redisTokens;
    @Value("${jwt.secret}") private String secret;
    @Value("${jwt.expiration}") private long expiration;
    @Value("${jwt.refresh-expiration}") private long refreshExpiration;

    public String generateToken(User user, UUID sessionId, String type) {
        long lifetime = "refresh".equals(type) ? refreshExpiration : expiration;
        if (lifetime <= 0) throw new IllegalStateException("JWT lifetime must be positive");
        return Jwts.builder().setSubject(user.getUsername()).setId(UUID.randomUUID().toString())
                .claim("uid", user.getId().toString()).claim("sid", sessionId.toString())
                .claim("type", type).claim("ver", user.getTokenVersion())
                .setIssuedAt(Date.from(deviceClock.instant())).setExpiration(Date.from(deviceClock.instant().plusMillis(lifetime)))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256).compact();
    }

    public Claims parse(String token) {
        Claims claims = Jwts.parserBuilder().setSigningKey(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)))
                .setClock(() -> Date.from(deviceClock.instant())).build().parseClaimsJws(token).getBody();
        if (claims.getSubject() == null || claims.getId() == null || claims.getExpiration() == null || !(claims.get("uid") instanceof String)
                || !(claims.get("sid") instanceof String) || !(claims.get("ver") instanceof Number)
                || !("access".equals(claims.get("type")) || "refresh".equals(claims.get("type")))) {
            throw new MalformedJwtException("Missing session claims");
        }
        return claims;
    }

    public boolean validateToken(String token, UserDetails details) {
        Claims claims = parse(token);
        if (!"access".equals(claims.get("type")) || !details.getUsername().equals(claims.getSubject())) return false;
        UUID userId = UUID.fromString(claims.get("uid", String.class));
        UUID sessionId = UUID.fromString(claims.get("sid", String.class));
        if (redisTokens.isBlacklisted(sessionId, claims.getId())) return false;
        User user = users.findById(userId).orElse(null);
        return user != null && user.getUsername().equals(claims.getSubject()) && matchesVersion(claims, user)
                && sessions.existsByIdAndUserIdAndRevokedFalseAndExpiresAtAfter(sessionId, userId, deviceClock.instant());
    }
    public boolean matchesVersion(Claims claims, User user) {
        Object version = claims.get("ver");
        return version instanceof Number number && number.longValue() == user.getTokenVersion();
    }
    public String extractUsername(String token) { return parse(token).getSubject(); }
    public Date extractExpiration(String token) { return parse(token).getExpiration(); }
    public <T> T extractClaim(String token, Function<Claims, T> resolver) { return resolver.apply(parse(token)); }
}
