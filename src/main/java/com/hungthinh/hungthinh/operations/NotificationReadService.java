package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.models.entities.bases.NotificationRecipient;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationReadService {
  private final EntityManager em;
  private final AccessPolicy access;
  private final Clock deviceClock;

  public long unread() {
    var user = access.requireRoles(UserRole.RESIDENT);
    return em.createQuery(
            "select count(r) from NotificationRecipient r where r.resident.id=:user and r.readAt is"
                + " null",
            Long.class)
        .setParameter("user", user.getId())
        .getSingleResult();
  }

  public Map<UUID, LocalDateTime> states(List<UUID> ids) {
    var user = access.requireRoles(UserRole.RESIDENT);
    if (ids == null || ids.isEmpty()) return Map.of();
    if (ids.size() > 100)
      throw new com.hungthinh.hungthinh.exceptions.UserMessageException(
          "Tối đa 100 thông báo mỗi lần");
    var result = new LinkedHashMap<UUID, LocalDateTime>();
    for (var r :
        em.createQuery(
                "from NotificationRecipient r where r.resident.id=:user and r.notification.id in"
                    + " :ids",
                NotificationRecipient.class)
            .setParameter("user", user.getId())
            .setParameter("ids", ids)
            .getResultList()) result.put(r.getNotification().getId(), r.getReadAt());
    return result;
  }

  @Transactional
  public void read(UUID id) {
    var user = access.requireRoles(UserRole.RESIDENT);
    var rows =
        em.createQuery(
                "from NotificationRecipient r where r.notification.id=:id and r.resident.id=:user",
                NotificationRecipient.class)
            .setParameter("id", id)
            .setParameter("user", user.getId())
            .setLockMode(LockModeType.PESSIMISTIC_WRITE)
            .getResultList();
    if (rows.isEmpty())
      throw new AccessDeniedException("Thông báo không được gửi cho tài khoản này");
    if (rows.getFirst().getReadAt() == null)
      rows.getFirst().setReadAt(LocalDateTime.now(deviceClock));
  }
}
