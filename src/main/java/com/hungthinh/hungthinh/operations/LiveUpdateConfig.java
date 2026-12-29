package com.hungthinh.hungthinh.operations;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.*;

@Configuration
public class LiveUpdateConfig {
  @Bean
  @ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true", matchIfMissing = true)
  RedisMessageListenerContainer uiMessages(
      RedisConnectionFactory connections, LiveUpdates updates) {
    var container = new RedisMessageListenerContainer();
    container.setConnectionFactory(connections);
    container.addMessageListener(
        (message, pattern) ->
            updates.deliver(new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8)),
        new ChannelTopic(updates.channel()));
    return container;
  }
}
