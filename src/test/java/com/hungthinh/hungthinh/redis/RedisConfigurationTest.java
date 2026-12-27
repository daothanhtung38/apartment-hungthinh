package com.hungthinh.hungthinh.redis;

import com.hungthinh.hungthinh.models.configunation.RedisInfrastructureConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.time.Clock;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RedisConfigurationTest {
    @Test void infrastructureBindsSettingsAndDoesNotRegisterTheSecurityFilterTwice() {
        var transport=mock(StringRedisTemplate.class);
        try(var context=new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test",Map.of("app.redis.enabled","false","app.redis.key-prefix","isolated:test")));
            context.registerBean(StringRedisTemplate.class,() -> transport);
            context.registerBean(RedisConnectionFactory.class,() -> mock(RedisConnectionFactory.class));
            context.registerBean(Clock.class,Clock::systemUTC);
            context.registerBean(JsonMapper.class,() -> JsonMapper.builder().build());
            context.register(RedisInfrastructureConfig.class,RedisDataCache.class,RedisTokenStore.class,
                    CacheInvalidationAspect.class,DistributedRateLimiter.class,ApiRateLimitFilter.class);
            context.refresh();
            clearInvocations(transport); // Ignore Spring's InitializingBean lifecycle callback.
            assertFalse(context.getBean(DistributedRateLimiter.class).enabled());
            assertEquals("isolated:test",context.getBean(RedisSettings.class).getKeyPrefix());
            assertFalse(context.getBean(FilterRegistrationBean.class).isEnabled());
            assertEquals("live",context.getBean(RedisDataCache.class).getOrLoad("financial","a",String.class,java.time.Duration.ofSeconds(1),() -> "live"));
            verifyNoInteractions(transport);
        }
    }
}
