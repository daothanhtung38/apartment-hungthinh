package com.hungthinh.hungthinh.redis;

import org.junit.jupiter.api.*;
import org.springframework.data.redis.RedisConnectionFailureException;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RedisTokenStoreTest {
    RedisTestSupport fixture;
    UUID sid;
    @BeforeEach void setup() { fixture = new RedisTestSupport(); sid = UUID.randomUUID(); }
    @Test void refreshHashIsWrittenAfterCommitWithRemainingLifetime() {
        fixture.tx.executeWithoutResult(status -> {
            fixture.tokens.rememberAfterCommit(sid,"only-a-hash",fixture.now.plusSeconds(60));
            assertNull(fixture.get(fixture.tokens.refreshKey(sid)));
        });
        assertEquals("only-a-hash",fixture.get(fixture.tokens.refreshKey(sid)));
        assertEquals(fixture.now.plusSeconds(60),fixture.expirations.get(fixture.tokens.refreshKey(sid)));
    }
    @Test void rollbackDoesNotPublishRefreshOrBlacklist() {
        fixture.tx.executeWithoutResult(status -> {
            fixture.tokens.rememberAfterCommit(sid,"hash",fixture.now.plusSeconds(60));
            fixture.tokens.revokeAfterCommit(sid,"access-jti",fixture.now.plusSeconds(30),fixture.now.plusSeconds(60));
            status.setRollbackOnly();
        });
        assertTrue(fixture.entries.isEmpty());
    }
    @Test void logoutDeletesRefreshAndBlacklistsCurrentTokenAndEntireSessionUntilExpiry() {
        fixture.tokens.rememberAfterCommit(sid,"hash",fixture.now.plusSeconds(60));
        fixture.tokens.revokeAfterCommit(sid,"access-jti",fixture.now.plusSeconds(30),fixture.now.plusSeconds(60));
        assertNull(fixture.get(fixture.tokens.refreshKey(sid)));
        assertEquals(fixture.now.plusSeconds(30),fixture.expirations.get(fixture.tokens.blacklistKey("access-jti")));
        assertEquals(fixture.now.plusSeconds(60),fixture.expirations.get(fixture.tokens.revokedSessionKey(sid)));
        assertTrue(fixture.tokens.isBlacklisted(sid,"older-access-jti"));
        fixture.now=fixture.now.plusSeconds(60);
        assertFalse(fixture.tokens.isBlacklisted(sid,"access-jti"));
    }
    @Test void delayedRefreshCallbackCannotRecreateLoggedOutSessionHash() {
        fixture.tokens.revokeAfterCommit(sid,"access-jti",fixture.now.plusSeconds(30),fixture.now.plusSeconds(60));
        fixture.tokens.rememberAfterCommit(sid,"stale-hash",fixture.now.plusSeconds(60));
        assertNull(fixture.get(fixture.tokens.refreshKey(sid)));
    }
    @Test void revokedSessionTtlCoversLongerAccessLifetime() {
        fixture.tokens.revokeAfterCommit(sid,"access-jti",fixture.now.plusSeconds(90),fixture.now.plusSeconds(60));
        assertEquals(fixture.now.plusSeconds(90),fixture.expirations.get(fixture.tokens.revokedSessionKey(sid)));
    }
    @Test void expiredStateIsNeverStored() {
        fixture.tokens.rememberAfterCommit(sid,"hash",fixture.now);
        fixture.tokens.revokeAfterCommit(sid,"access-jti",fixture.now,fixture.now);
        assertTrue(fixture.entries.isEmpty());
    }
    @Test void unavailableRedisDefersToMandatoryDatabaseValidation() {
        when(fixture.redis.hasKey(anyString())).thenThrow(new RedisConnectionFailureException("offline"));
        assertFalse(fixture.tokens.isBlacklisted(sid,"access-jti"));
    }
    @Test void noCrossSlotMultiGetIsNeeded() {
        fixture.entries.put(fixture.tokens.blacklistKey("access-jti"),"1");
        assertTrue(fixture.tokens.isBlacklisted(sid,"access-jti"));
        verify(fixture.values,never()).multiGet(any());
    }
}
