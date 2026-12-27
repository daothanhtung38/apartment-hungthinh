package com.hungthinh.hungthinh.redis;

import com.hungthinh.hungthinh.models.security.TokenHashes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.*;
import java.util.function.Supplier;

@Component @RequiredArgsConstructor @Slf4j
public class RedisDataCache {
    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final RedisSettings settings;
    private static final DefaultRedisScript<String> GUARDED_PUT = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
              return redis.call('SET', KEYS[2], ARGV[2], 'PX', ARGV[3])
            end
            return nil
            """, String.class);

    public record Ticket(String namespace, String generation) {}
    public static RedisDataCache disabled() {
        RedisSettings settings = new RedisSettings(); settings.setEnabled(false);
        return new RedisDataCache(null, JsonMapper.builder().build(), settings);
    }
    public Duration financialTtl() { return settings.getFinancialTtl(); }
    public Duration apartmentTtl() { return settings.getApartmentTtl(); }
    public Duration voteTtl(boolean active) { return active ? settings.getActiveVoteTtl() : settings.getVoteTtl(); }
    public String key(Object... values) { return TokenHashes.sha256(json.writeValueAsString(values)); }

    public Ticket snapshot(String namespace) {
        if (!enabled()) return new Ticket(namespace, null);
        try {
            String versionKey = versionKey(namespace);
            String generation = redis.opsForValue().get(versionKey);
            if (generation == null) {
                redis.opsForValue().setIfAbsent(versionKey, UUID.randomUUID().toString());
                generation = redis.opsForValue().get(versionKey);
            }
            return new Ticket(namespace, generation);
        } catch (RuntimeException exception) {
            unavailable("read generation");
            return new Ticket(namespace, null);
        }
    }

    public <T> T getOrLoad(String namespace, String key, Class<T> type, Duration ttl, Supplier<T> loader) {
        return getOrLoad(snapshot(namespace), key, json.constructType(type), ttl, loader);
    }
    public <T> T getOrLoad(String namespace, String key, TypeReference<T> type, Duration ttl, Supplier<T> loader) {
        return getOrLoad(snapshot(namespace), key, json.constructType(type), ttl, loader);
    }
    public <T> T getOrLoad(Ticket ticket, String key, Class<T> type, Duration ttl, Supplier<T> loader) {
        return getOrLoad(ticket, key, json.constructType(type), ttl, loader);
    }
    private <T> T getOrLoad(Ticket ticket, String key, JavaType type, Duration ttl, Supplier<T> loader) {
        if (ticket.generation() == null || !enabled()) return loader.get();
        String dataKey = base(ticket.namespace()) + ticket.generation() + ":" + key;
        try {
            String cached = redis.opsForValue().get(dataKey);
            if (cached != null) {
                try {
                    T value = json.readValue(cached, type);
                    if (value != null) return value;
                    redis.delete(dataKey);
                }
                catch (RuntimeException corruptEntry) { redis.delete(dataKey); }
            }
        } catch (RuntimeException exception) { unavailable("read data"); }

        T result = loader.get(); // Business errors must propagate, never be swallowed or cached.
        if (result != null) {
            try {
                String serialized = json.writeValueAsString(result);
                AfterCommit.run(() -> {
                    try {
                        redis.execute(GUARDED_PUT, List.of(versionKey(ticket.namespace()), dataKey),
                                ticket.generation(), serialized, Long.toString(ttl.toMillis()));
                    } catch (RuntimeException exception) { unavailable("write data"); }
                });
            } catch (RuntimeException exception) { unavailable("serialize data"); }
        }
        return result;
    }

    public void invalidateAfterCommit(String namespace) {
        if (!enabled()) return;
        AfterCommit.run(() -> {
            try { redis.opsForValue().set(versionKey(namespace), UUID.randomUUID().toString()); }
            catch (RuntimeException exception) { unavailable("invalidate"); }
        });
    }
    String versionKey(String namespace) { return base(namespace) + "generation"; }
    private String base(String namespace) { return settings.getKeyPrefix() + ":cache:{" + namespace + "}:"; }
    private boolean enabled() { return settings.isEnabled() && settings.isCacheEnabled(); }
    private void unavailable(String operation) { log.warn("Redis cache unavailable during {}; using database/TTL fallback", operation); }
}
