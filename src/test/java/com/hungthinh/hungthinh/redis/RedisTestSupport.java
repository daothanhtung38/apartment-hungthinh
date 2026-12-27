package com.hungthinh.hungthinh.redis;

import org.springframework.data.redis.core.*;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.transaction.*;
import org.springframework.transaction.support.*;
import tools.jackson.databind.json.JsonMapper;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Test double for Redis transport. Lua/CAS integration still requires a real Redis server. */
class RedisTestSupport {
    final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked") final ValueOperations<String,String> values = mock(ValueOperations.class);
    final Map<String,String> entries = new ConcurrentHashMap<>();
    final Map<String,Instant> expirations = new ConcurrentHashMap<>();
    final RedisSettings settings = new RedisSettings();
    final JsonMapper json = JsonMapper.builder().build();
    Instant now = Instant.parse("2026-12-25T05:00:00Z");
    final Clock clock = new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    };
    final RedisDataCache cache = new RedisDataCache(redis,json,settings);
    final RedisTokenStore tokens = new RedisTokenStore(redis,settings,clock);
    final TransactionTemplate tx = new TransactionTemplate(new TestTransactions());

    @SuppressWarnings("unchecked")
    RedisTestSupport() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(c -> get(c.getArgument(0)));
        when(values.setIfAbsent(anyString(),anyString())).thenAnswer(c -> entries.putIfAbsent(c.getArgument(0),c.getArgument(1)) == null);
        doAnswer(c -> { entries.put(c.getArgument(0),c.getArgument(1)); expirations.remove(c.getArgument(0)); return null; })
                .when(values).set(anyString(),anyString());
        doAnswer(c -> { put(c.getArgument(0),c.getArgument(1),c.getArgument(2)); return null; })
                .when(values).set(anyString(),anyString(),any(Duration.class));
        when(redis.hasKey(anyString())).thenAnswer(c -> get(c.getArgument(0)) != null);
        when(redis.delete(anyString())).thenAnswer(c -> entries.remove(c.getArgument(0)) != null);
        when(redis.execute(any(RedisScript.class),anyList(),anyString(),anyString(),anyString())).thenAnswer(c -> {
            List<String> keys = c.getArgument(1);
            if (Objects.equals(get(keys.getFirst()),c.getArgument(2))) {
                put(keys.get(1),c.getArgument(3),Duration.ofMillis(Long.parseLong(c.getArgument(4))));
                return "OK";
            }
            return null;
        });
        when(redis.execute(any(RedisScript.class),anyList(),anyString(),anyString())).thenAnswer(c -> {
            List<String> keys = c.getArgument(1);
            if (get(keys.getFirst()) == null) {
                put(keys.get(1),c.getArgument(2),Duration.ofMillis(Long.parseLong(c.getArgument(3))));
                return "OK";
            }
            return null;
        });
    }
    String get(String key) {
        if (expirations.containsKey(key) && !expirations.get(key).isAfter(now)) { entries.remove(key); expirations.remove(key); }
        return entries.get(key);
    }
    void put(String key,String value,Duration ttl) { entries.put(key,value); expirations.put(key,now.plus(ttl)); }
    String dataKey(String namespace) {
        return entries.keySet().stream().filter(key -> key.contains(":cache:{"+namespace+"}:") && !key.endsWith(":generation"))
                .findFirst().orElseThrow();
    }
    static class TestTransactions extends AbstractPlatformTransactionManager {
        @Override protected Object doGetTransaction() { return new Object(); }
        @Override protected void doBegin(Object transaction, TransactionDefinition definition) {}
        @Override protected void doCommit(DefaultTransactionStatus status) {}
        @Override protected void doRollback(DefaultTransactionStatus status) {}
    }
}
