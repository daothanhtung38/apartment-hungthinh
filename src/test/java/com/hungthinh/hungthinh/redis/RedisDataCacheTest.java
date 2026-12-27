package com.hungthinh.hungthinh.redis;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentGetResponse;
import com.hungthinh.hungthinh.models.dtos.financial.*;
import com.hungthinh.hungthinh.models.global.PageResponse;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.redis.RedisConnectionFailureException;
import tools.jackson.core.type.TypeReference;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RedisDataCacheTest {
    RedisTestSupport fixture;
    @BeforeEach void setup() { fixture = new RedisTestSupport(); }
    @Test void financialRoundTripPreservesNestedMoneyAndDatesAndUsesTtl() {
        OutstandingReportResponse report = OutstandingReportResponse.builder().totalOutstanding(new BigDecimal("125.50"))
                .outstandingDetails(List.of(OutstandingReportResponse.OutstandingDetail.builder().invoiceNumber("HD001")
                        .dueDate(LocalDate.of(2026,12,1)).outstandingAmount(new BigDecimal("125.50")).build())).build();
        AtomicInteger loads = new AtomicInteger();
        var first = fixture.cache.getOrLoad("financial","a",OutstandingReportResponse.class,Duration.ofSeconds(60),() -> { loads.incrementAndGet(); return report; });
        var second = fixture.cache.getOrLoad("financial","a",OutstandingReportResponse.class,Duration.ofSeconds(60),() -> { throw new AssertionError("cache missed"); });
        assertNotSame(first,second); assertEquals(first.getTotalOutstanding(),second.getTotalOutstanding());
        assertEquals(LocalDate.of(2026,12,1),second.getOutstandingDetails().getFirst().getDueDate());
        assertEquals(1,loads.get()); assertEquals(fixture.now.plusSeconds(60),fixture.expirations.get(fixture.dataKey("financial")));
    }
    @Test void paginatedDtoUsesExplicitGenericTypesRatherThanMaps() {
        var report = new PageResponse<>(List.of(ApartmentGetResponse.builder().id(UUID.randomUUID()).apartmentNumber("A101").build()),0,20,1,1,true,true);
        TypeReference<PageResponse<ApartmentGetResponse>> type = new TypeReference<>() {};
        fixture.cache.getOrLoad("apartments","page",type,Duration.ofMinutes(1),() -> report);
        var hit = fixture.cache.getOrLoad("apartments","page",type,Duration.ofMinutes(1),() -> { throw new AssertionError(); });
        assertInstanceOf(ApartmentGetResponse.class,hit.content().getFirst()); assertEquals("A101",hit.content().getFirst().getApartmentNumber());
    }
    @Test void expiryRecomputesAndInvalidationChangesGeneration() {
        AtomicInteger loads = new AtomicInteger();
        java.util.function.Supplier<Integer> loader = loads::incrementAndGet;
        assertEquals(1,fixture.cache.getOrLoad("financial","a",Integer.class,Duration.ofSeconds(1),loader));
        fixture.now = fixture.now.plusSeconds(1);
        assertEquals(2,fixture.cache.getOrLoad("financial","a",Integer.class,Duration.ofSeconds(1),loader));
        fixture.cache.invalidateAfterCommit("financial");
        assertEquals(3,fixture.cache.getOrLoad("financial","a",Integer.class,Duration.ofSeconds(1),loader));
    }
    @Test void staleLoaderCannotPublishAfterConcurrentInvalidation() {
        var ticket = fixture.cache.snapshot("financial");
        fixture.cache.getOrLoad(ticket,"a",String.class,Duration.ofMinutes(1),() -> {
            fixture.cache.invalidateAfterCommit("financial"); return "old";
        });
        assertEquals("fresh",fixture.cache.getOrLoad("financial","a",String.class,Duration.ofMinutes(1),() -> "fresh"));
        assertFalse(fixture.entries.values().contains("\"old\""));
    }
    @Test void cacheAndInvalidationWritesWaitForCommitAndSkipRollback() {
        fixture.tx.executeWithoutResult(status -> {
            fixture.cache.getOrLoad("financial","a",String.class,Duration.ofMinutes(1),() -> "rolled-back");
            fixture.cache.invalidateAfterCommit("financial"); status.setRollbackOnly();
        });
        assertFalse(fixture.entries.values().contains("\"rolled-back\""));
        String generation = fixture.get(fixture.cache.versionKey("financial"));
        fixture.tx.executeWithoutResult(status -> {
            fixture.cache.invalidateAfterCommit("financial"); assertEquals(generation,fixture.get(fixture.cache.versionKey("financial")));
        });
        assertNotEquals(generation,fixture.get(fixture.cache.versionKey("financial")));
    }
    @ParameterizedTest @ValueSource(strings={"not-json","null"})
    void corruptOrNullEntriesAreRebuilt(String corrupt) {
        fixture.cache.getOrLoad("financial","a",String.class,Duration.ofMinutes(1),() -> "first");
        fixture.entries.put(fixture.dataKey("financial"),corrupt);
        assertEquals("rebuilt",fixture.cache.getOrLoad("financial","a",String.class,Duration.ofMinutes(1),() -> "rebuilt"));
    }
    @Test void redisFailureFallsBackButBusinessErrorsPropagate() {
        when(fixture.values.get(anyString())).thenThrow(new RedisConnectionFailureException("offline"));
        assertEquals("database",fixture.cache.getOrLoad("financial","a",String.class,Duration.ofMinutes(1),() -> "database"));
        assertThrows(UserMessageException.class,() -> fixture.cache.getOrLoad("financial","b",String.class,Duration.ofMinutes(1),() -> { throw new UserMessageException("business"); }));
    }
    @Test void disappearingGenerationNeverReusesOldNamespaceVersion() {
        fixture.cache.getOrLoad("financial","a",String.class,Duration.ofMinutes(1),() -> "old");
        String first = fixture.get(fixture.cache.versionKey("financial")); fixture.entries.remove(fixture.cache.versionKey("financial"));
        assertEquals("new",fixture.cache.getOrLoad("financial","a",String.class,Duration.ofMinutes(1),() -> "new"));
        assertNotEquals(first,fixture.get(fixture.cache.versionKey("financial")));
    }
    @Test void hashedKeysDistinguishNullAndSeparateParameterBoundaries() {
        assertNotEquals(fixture.cache.key("a:b","c"),fixture.cache.key("a","b:c"));
        assertNotEquals(fixture.cache.key((Object)null),fixture.cache.key("null"));
        assertFalse(fixture.cache.key("personal-name").contains("personal-name"));
    }
    @Test void disabledCacheNeverTouchesRedis() {
        fixture.settings.setCacheEnabled(false);
        fixture.cache.getOrLoad("financial","a",String.class,Duration.ofMinutes(1),() -> "database");
        fixture.cache.invalidateAfterCommit("financial"); verifyNoInteractions(fixture.redis);
    }
}
