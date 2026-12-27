package com.hungthinh.hungthinh.redis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import java.time.*;
import java.util.*;

@Component @RequiredArgsConstructor @Slf4j
public class RedisTokenStore {
    private final StringRedisTemplate redis;
    private final RedisSettings settings;
    private final Clock deviceClock;
    private static final DefaultRedisScript<String> REMEMBER = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 0 then
              return redis.call('SET', KEYS[2], ARGV[1], 'PX', ARGV[2])
            end
            return nil
            """, String.class);

    public static RedisTokenStore disabled() {
        RedisSettings settings = new RedisSettings(); settings.setEnabled(false);
        return new RedisTokenStore(null, settings, Clock.systemUTC());
    }
    public void rememberAfterCommit(UUID sessionId, String refreshHash, Instant expiresAt) {
        if (!enabled()) return;
        AfterCommit.run(() -> {
            try {
                Duration ttl = Duration.between(deviceClock.instant(), expiresAt);
                if (ttl.isPositive()) redis.execute(REMEMBER, List.of(revokedSessionKey(sessionId), refreshKey(sessionId)),
                        refreshHash, Long.toString(ttl.toMillis()));
            } catch (RuntimeException exception) { unavailable(); }
        });
    }
    public void revokeAfterCommit(UUID sessionId, String accessId, Instant accessExpiresAt, Instant sessionExpiresAt) {
        if (!enabled()) return;
        AfterCommit.run(() -> {
            try {
                Instant now = deviceClock.instant();
                Instant sessionUntil = sessionExpiresAt.isAfter(accessExpiresAt) ? sessionExpiresAt : accessExpiresAt;
                Duration sessionTtl = Duration.between(now, sessionUntil);
                Duration accessTtl = Duration.between(now, accessExpiresAt);
                if (sessionTtl.isPositive()) redis.opsForValue().set(revokedSessionKey(sessionId), "1", sessionTtl);
                if (accessTtl.isPositive()) redis.opsForValue().set(blacklistKey(accessId), "1", accessTtl);
                redis.delete(refreshKey(sessionId));
            } catch (RuntimeException exception) { unavailable(); }
        });
    }
    public boolean isBlacklisted(UUID sessionId, String tokenId) {
        if (!enabled()) return false;
        try {
            // Separate commands also work when session and jti live in different Redis Cluster slots.
            return Boolean.TRUE.equals(redis.hasKey(revokedSessionKey(sessionId)))
                    || Boolean.TRUE.equals(redis.hasKey(blacklistKey(tokenId)));
        } catch (RuntimeException exception) {
            unavailable();
            return false; // The caller MUST still validate the durable database session and tokenVersion.
        }
    }
    String refreshKey(UUID id) { return settings.getKeyPrefix() + ":auth:{" + id + "}:refresh"; }
    String revokedSessionKey(UUID id) { return settings.getKeyPrefix() + ":auth:{" + id + "}:revoked"; }
    String blacklistKey(String id) { return settings.getKeyPrefix() + ":auth:blacklist:" + id; }
    private boolean enabled() { return settings.isEnabled() && settings.isTokensEnabled(); }
    private void unavailable() { log.warn("Redis token store unavailable; durable database session checks remain required"); }
}
