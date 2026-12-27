package com.hungthinh.hungthinh.redis;

import io.github.bucket4j.*;
import io.github.bucket4j.distributed.BucketProxy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import org.junit.jupiter.api.*;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DistributedRateLimiterTest {
    @Test @SuppressWarnings("unchecked")
    void instancesShareTheSameBucketKeysAndBucket4jRefillBehavior() {
        RedisSettings settings = new RedisSettings(); settings.setLoginCapacity(2);
        ProxyManager<String> manager = mock(ProxyManager.class);
        Map<String,BucketProxy> buckets = new ConcurrentHashMap<>();
        AtomicLong nanos = new AtomicLong();
        TimeMeter time = new TimeMeter() {
            @Override public long currentTimeNanos() { return nanos.get(); }
            @Override public boolean isWallClockBased() { return false; }
        };
        when(manager.getProxy(anyString(),any(Supplier.class))).thenAnswer(c -> buckets.computeIfAbsent(c.getArgument(0),key -> {
            BucketConfiguration config = ((Supplier<BucketConfiguration>) c.getArgument(1)).get();
            Bucket local = Bucket.builder().addLimit(config.getBandwidths()[0]).withCustomTimePrecision(time).build();
            BucketProxy proxy = mock(BucketProxy.class);
            when(proxy.tryConsumeAndReturnRemaining(anyLong())).thenAnswer(call -> local.tryConsumeAndReturnRemaining(call.getArgument(0)));
            return proxy;
        }));
        var first = new DistributedRateLimiter(mock(RedisConnectionFactory.class),settings);
        var second = new DistributedRateLimiter(mock(RedisConnectionFactory.class),settings);
        ReflectionTestUtils.setField(first,"proxyManager",manager); ReflectionTestUtils.setField(second,"proxyManager",manager);
        assertTrue(first.login("127.0.0.1").allowed());
        assertTrue(second.login("127.0.0.1").allowed());
        var rejected = first.login("127.0.0.1");
        assertFalse(rejected.allowed()); assertEquals(30,rejected.retryAfterSeconds());
        assertEquals(1,buckets.size()); assertTrue(second.login("127.0.0.2").allowed());
        nanos.addAndGet(Duration.ofSeconds(30).toNanos()); assertTrue(second.login("127.0.0.1").allowed());
        assertTrue(buckets.keySet().stream().noneMatch(key -> key.contains("127.0.0.1")));
    }
    @Test void disabledLimiterDoesNotCreateConnection() {
        RedisSettings settings = new RedisSettings(); settings.setRateLimitEnabled(false);
        var factory = mock(RedisConnectionFactory.class);
        assertTrue(new DistributedRateLimiter(factory,settings).login("127.0.0.1").allowed()); verifyNoInteractions(factory);
    }
}
