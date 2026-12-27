package com.hungthinh.hungthinh.redis;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import java.time.Duration;

@ConfigurationProperties("app.redis")
@Validated @Getter @Setter
public class RedisSettings {
    private boolean enabled = true;
    private boolean cacheEnabled = true;
    private boolean tokensEnabled = true;
    private boolean rateLimitEnabled = true;
    @NotBlank @Pattern(regexp = "[A-Za-z0-9:_-]{1,80}")
    private String keyPrefix = "hungthinh:v1";
    @NotNull private Duration financialTtl = Duration.ofSeconds(60);
    @NotNull private Duration apartmentTtl = Duration.ofSeconds(60);
    @NotNull private Duration voteTtl = Duration.ofSeconds(30);
    @NotNull private Duration activeVoteTtl = Duration.ofSeconds(5);
    @Min(1) @Max(10000) private long loginCapacity = 10;
    @NotNull private Duration loginPeriod = Duration.ofMinutes(1);
    @Min(1) @Max(10000) private long feedbackCapacity = 5;
    @NotNull private Duration feedbackPeriod = Duration.ofMinutes(1);
    @NotNull private Duration rateLimitTimeout = Duration.ofSeconds(2);

    @AssertTrue(message = "Redis TTL, periods and timeout must be positive and at most one day")
    public boolean isDurationConfigurationValid() {
        return java.util.stream.Stream.of(financialTtl, apartmentTtl, voteTtl, activeVoteTtl,
                loginPeriod, feedbackPeriod, rateLimitTimeout)
                .allMatch(value -> value != null && value.toMillis() >= 1 && value.compareTo(Duration.ofDays(1)) <= 0);
    }
}
