package com.hungthinh.hungthinh.models.configunation;

import com.hungthinh.hungthinh.redis.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.*;

@Configuration
@EnableAspectJAutoProxy(proxyTargetClass = true)
@EnableConfigurationProperties(RedisSettings.class)
public class RedisInfrastructureConfig {
    @Bean
    public FilterRegistrationBean<ApiRateLimitFilter> rateLimitFilterRegistration(ApiRateLimitFilter filter) {
        FilterRegistrationBean<ApiRateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false); // It runs once, inside Spring Security, after JWT authentication.
        return registration;
    }
}
