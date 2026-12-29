package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.models.security.AccessPolicy;
import java.util.*;
import java.util.concurrent.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@RequiredArgsConstructor
public class LiveUpdates {
  public static final String CHANNEL = "hungthinh:ui-invalidation";

  private record Client(SseEmitter emitter, UUID userId) {}

  private final Set<Client> clients = ConcurrentHashMap.newKeySet();
  private final AccessPolicy access;
  private final ObjectProvider<StringRedisTemplate> redis;
  private final com.hungthinh.hungthinh.redis.RedisSettings settings;

  public SseEmitter subscribe() {
    var actor = access.currentUser();
    var emitter = new SseEmitter(55_000L);
    var client = new Client(emitter, actor.getId());
    clients.add(client);
    Runnable remove = () -> clients.remove(client);
    emitter.onCompletion(remove);
    emitter.onTimeout(
        () -> {
          remove.run();
          emitter.complete();
        });
    emitter.onError(e -> remove.run());
    try {
      emitter.send(SseEmitter.event().name("ready").data("connected"));
    } catch (Exception e) {
      clients.remove(client);
    }
    return emitter;
  }

  public String channel() {
    return settings.getKeyPrefix() + ":" + CHANNEL;
  }

  public void changed() {
    changed(null);
  }

  public void changed(Set<UUID> recipients) {
    String payload =
        recipients == null
            ? "*"
            : recipients.stream()
                .map(UUID::toString)
                .sorted()
                .collect(java.util.stream.Collectors.joining(","));
    Runnable publish =
        () -> {
          var template = settings.isEnabled() ? redis.getIfAvailable() : null;
          if (template != null)
            try {
              template.convertAndSend(channel(), payload);
              return;
            } catch (RuntimeException ignored) {
            }
          deliver(payload);
        };
    if (TransactionSynchronizationManager.isSynchronizationActive())
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              publish.run();
            }
          });
    else publish.run();
  }

  // Only an invalidation hint is broadcast, never IDs, counts, titles, payment data or recipient
  // identity.
  public void deliver(String payload) {
    Set<UUID> recipients = new HashSet<>();
    if (!"*".equals(payload)) {
      if (payload.isBlank()) return;
      try {
        for (String id : payload.split(",")) recipients.add(UUID.fromString(id));
      } catch (IllegalArgumentException e) {
        return;
      }
    }
    for (var client : clients)
      if ("*".equals(payload) || recipients.contains(client.userId()))
        try {
          client.emitter().send(SseEmitter.event().name("changed").data("refresh"));
        } catch (Exception e) {
          clients.remove(client);
          client.emitter().complete();
        }
  }
}
