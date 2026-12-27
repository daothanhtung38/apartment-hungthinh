package com.hungthinh.hungthinh.redis;

import com.hungthinh.hungthinh.models.security.TokenHashes;
import io.github.bucket4j.*;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.lettuce.core.*;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.cluster.RedisClusterClient;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import io.lettuce.core.codec.*;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.stereotype.Component;
import java.time.Duration;

@Component @RequiredArgsConstructor
public class DistributedRateLimiter {
    private final RedisConnectionFactory factory;
    private final RedisSettings settings;
    private volatile ProxyManager<String> proxyManager;
    private AutoCloseable connection;
    public record Decision(boolean allowed, long remaining, long retryAfterSeconds) {}

    public boolean enabled() { return settings.isEnabled() && settings.isRateLimitEnabled(); }
    public Decision login(String address) { return consume("login", address, settings.getLoginCapacity(), settings.getLoginPeriod()); }
    public Decision feedback(String userId) { return consume("feedback", userId, settings.getFeedbackCapacity(), settings.getFeedbackPeriod()); }

    private Decision consume(String route, String identity, long capacity, Duration period) {
        if (!enabled()) return new Decision(true, Long.MAX_VALUE, 0);
        String key = settings.getKeyPrefix() + ":rate:" + route + ":" + capacity + ":" + period.toMillis() + ":" + TokenHashes.sha256(identity);
        BucketConfiguration configuration = BucketConfiguration.builder()
                .addLimit(limit -> limit.capacity(capacity).refillGreedy(capacity, period)).build();
        ConsumptionProbe probe = manager().getProxy(key, () -> configuration).tryConsumeAndReturnRemaining(1);
        long nanos = probe.getNanosToWaitForRefill();
        long seconds = nanos / 1_000_000_000L + (nanos % 1_000_000_000L == 0 ? 0 : 1);
        return new Decision(probe.isConsumed(), probe.getRemainingTokens(), probe.isConsumed() ? 0 : Math.max(1, seconds));
    }
    private ProxyManager<String> manager() {
        ProxyManager<String> existing = proxyManager;
        if (existing != null) return existing;
        synchronized (this) {
            if (proxyManager != null) return proxyManager;
            if (!(factory instanceof LettuceConnectionFactory lettuce)) throw new IllegalStateException("Bucket4j requires Lettuce");
            var codec = RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE);
            var expiry = ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(Duration.ofSeconds(10));
            if (lettuce.getNativeClient() instanceof RedisClient client) {
                StatefulRedisConnection<String, byte[]> state = client.connect(codec);
                connection = state;
                proxyManager = Bucket4jLettuce.casBasedBuilder(state).expirationAfterWrite(expiry)
                        .requestTimeout(settings.getRateLimitTimeout()).build();
            } else if (lettuce.getNativeClient() instanceof RedisClusterClient cluster) {
                StatefulRedisClusterConnection<String, byte[]> state = cluster.connect(codec);
                connection = state;
                proxyManager = Bucket4jLettuce.casBasedBuilder(state).expirationAfterWrite(expiry)
                        .requestTimeout(settings.getRateLimitTimeout()).build();
            } else throw new IllegalStateException("Unsupported Redis client");
            return proxyManager;
        }
    }
    @PreDestroy public synchronized void close() throws Exception { if (connection != null) connection.close(); }
}
