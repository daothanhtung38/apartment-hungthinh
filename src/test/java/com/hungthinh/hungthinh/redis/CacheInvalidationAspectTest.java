package com.hungthinh.hungthinh.redis;
import org.junit.jupiter.api.*;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import static org.junit.jupiter.api.Assertions.*;

class CacheInvalidationAspectTest {
    @Test void successfulWritesInvalidateOnlyAfterCommitAndRollbackLeavesCacheUsable() {
        var fixture=new RedisTestSupport();
        var proxyFactory=new AspectJProxyFactory(new Writer()); proxyFactory.addAspect(new CacheInvalidationAspect(fixture.cache));
        Writer writer=proxyFactory.getProxy();
        String initial=fixture.cache.snapshot("financial").generation();
        fixture.tx.executeWithoutResult(status -> {
            writer.write(); assertEquals(initial,fixture.cache.snapshot("financial").generation()); status.setRollbackOnly();
        });
        assertEquals(initial,fixture.cache.snapshot("financial").generation());
        fixture.tx.executeWithoutResult(status -> writer.write());
        assertNotEquals(initial,fixture.cache.snapshot("financial").generation());
        String committed=fixture.cache.snapshot("financial").generation();
        assertThrows(IllegalStateException.class,writer::fail);
        assertEquals(committed,fixture.cache.snapshot("financial").generation());
    }
    public static class Writer {
        @InvalidateCaches({"financial"}) public void write() {}
        @InvalidateCaches({"financial"}) public void fail() { throw new IllegalStateException("rollback"); }
    }
}
