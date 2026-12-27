package com.hungthinh.hungthinh.redis;

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.annotation.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Aspect @Component @RequiredArgsConstructor
@Order(Ordered.LOWEST_PRECEDENCE - 1)
public class CacheInvalidationAspect {
    private final RedisDataCache cache;
    @AfterReturning("@annotation(invalidation)")
    public void invalidate(InvalidateCaches invalidation) {
        for (String namespace : invalidation.value()) cache.invalidateAfterCommit(namespace);
    }
}
