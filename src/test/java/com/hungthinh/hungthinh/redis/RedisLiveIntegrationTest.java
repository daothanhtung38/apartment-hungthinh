package com.hungthinh.hungthinh.redis;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import tools.jackson.databind.json.JsonMapper;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in against an isolated real Redis, never FLUSHDB/FLUSHALL. */
@EnabledIfEnvironmentVariable(named="RUN_REDIS_INTEGRATION_TESTS",matches="true")
class RedisLiveIntegrationTest {
    LettuceConnectionFactory factory;
    StringRedisTemplate redis;
    RedisSettings settings;
    @BeforeEach void setup() {
        var standalone=new RedisStandaloneConfiguration(System.getenv().getOrDefault("TEST_REDIS_HOST","127.0.0.1"),
                Integer.parseInt(System.getenv().getOrDefault("TEST_REDIS_PORT","6379")));
        String password=System.getenv("TEST_REDIS_PASSWORD"); if(password!=null) standalone.setPassword(password);
        var client=LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(3)).build();
        factory=new LettuceConnectionFactory(standalone,client); factory.afterPropertiesSet(); factory.start();
        redis=new StringRedisTemplate(factory); settings=new RedisSettings();
        settings.setKeyPrefix("hungthinh:test:"+UUID.randomUUID());
    }
    @AfterEach void cleanup() {
        if(redis!=null) {
            try(var cursor=redis.scan(ScanOptions.scanOptions().match(settings.getKeyPrefix()+":*").count(100).build())) {
                cursor.forEachRemaining(redis::delete);
            } finally { factory.destroy(); }
        }
    }
    @Test void realLuaCacheAndLogoutBlacklistsHaveExpectedTtls() {
        var cache=new RedisDataCache(redis,JsonMapper.builder().build(),settings);
        assertEquals("first",cache.getOrLoad("financial","a",String.class,Duration.ofSeconds(60),() -> "first"));
        assertEquals("first",cache.getOrLoad("financial","a",String.class,Duration.ofSeconds(60),() -> "second"));
        cache.invalidateAfterCommit("financial");
        assertEquals("second",cache.getOrLoad("financial","a",String.class,Duration.ofSeconds(60),() -> "second"));
        var tokens=new RedisTokenStore(redis,settings,Clock.systemUTC()); UUID sid=UUID.randomUUID(); Instant now=Instant.now();
        tokens.rememberAfterCommit(sid,"hash",now.plusSeconds(60)); assertEquals("hash",redis.opsForValue().get(tokens.refreshKey(sid)));
        tokens.revokeAfterCommit(sid,"jti",now.plusSeconds(30),now.plusSeconds(60));
        assertTrue(tokens.isBlacklisted(sid,"other-jti")); assertNull(redis.opsForValue().get(tokens.refreshKey(sid)));
        assertTrue(redis.getExpire(tokens.blacklistKey("jti"))>0);
        tokens.rememberAfterCommit(sid,"stale-hash",now.plusSeconds(60)); assertNull(redis.opsForValue().get(tokens.refreshKey(sid)));
    }
    @Test void concurrentRequestsAcrossTwoManagersCannotOverspendTheRedisBucket() throws Exception {
        settings.setLoginCapacity(10); settings.setLoginPeriod(Duration.ofHours(1));
        var first=new DistributedRateLimiter(factory,settings); var second=new DistributedRateLimiter(factory,settings);
        AtomicInteger allowed=new AtomicInteger();
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> jobs=new ArrayList<>();
            for(int i=0;i<40;i++) {
                final var limiter=i%2==0?first:second;
                jobs.add(pool.submit(() -> { if(limiter.login("same-ip").allowed()) allowed.incrementAndGet(); }));
            }
            for(var job:jobs) job.get(15,TimeUnit.SECONDS);
            assertEquals(10,allowed.get());
        } finally { first.close(); second.close(); }
    }
}
