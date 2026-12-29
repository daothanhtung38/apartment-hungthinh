package com.hungthinh.hungthinh.operations;

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.annotation.*;
import org.springframework.stereotype.Component;

@Aspect
@Component
@RequiredArgsConstructor
public class LiveUpdateAspect {
  private final LiveUpdates updates;
  private final jakarta.persistence.EntityManager em;
  private final com.hungthinh.hungthinh.models.security.AccessPolicy access;

  @AfterReturning(
      "execution(public * com.hungthinh.hungthinh.services.implement.*.send*(..)) ||"
          + " execution(public * com.hungthinh.hungthinh.services.implement.*.update*(..)) ||"
          + " execution(public * com.hungthinh.hungthinh.services.implement.*.create*(..)) ||"
          + " execution(public * com.hungthinh.hungthinh.services.implement.*.assign*(..)) ||"
          + " execution(public *"
          + " com.hungthinh.hungthinh.services.implement.SePayService.receive(..)) ||"
          + " execution(public *"
          + " com.hungthinh.hungthinh.operations.ReconciliationService.resolve(..)) ||"
          + " execution(public *"
          + " com.hungthinh.hungthinh.operations.NotificationReadService.read(..)) ||"
          + " execution(public *"
          + " com.hungthinh.hungthinh.operations.FeedbackCollaborationService.comment(..))")
  public void changed(org.aspectj.lang.JoinPoint call) {
    if (!call.getTarget().getClass().getSimpleName().equals("NotificationService")) {
      if (call.getTarget() instanceof NotificationReadService)
        updates.changed(java.util.Set.of(access.currentUser().getId()));
      else updates.changed();
    }
  }

  @Around(
      "execution(public *"
          + " com.hungthinh.hungthinh.services.implement.NotificationService.sendNotification(..))"
          + " || execution(public *"
          + " com.hungthinh.hungthinh.services.implement.NotificationService.updateNotification(..))"
          + " || execution(public *"
          + " com.hungthinh.hungthinh.services.implement.NotificationService.deleteNotification(..))")
  public Object notification(org.aspectj.lang.ProceedingJoinPoint call) throws Throwable {
    java.util.Set<java.util.UUID> recipients = new java.util.HashSet<>();
    java.util.UUID id = call.getArgs()[0] instanceof java.util.UUID uuid ? uuid : null;
    if (id != null) recipients.addAll(recipientIds(id));
    Object result = call.proceed();
    if (result instanceof com.hungthinh.hungthinh.models.global.ApiResult<?> api
        && api.getData()
            instanceof
            com.hungthinh.hungthinh.models.dtos.notification.NotificationSendResponse sent)
      id = sent.id();
    if (id != null) recipients.addAll(recipientIds(id));
    recipients.addAll(
        em.createQuery("select u.id from User u where u.role in (:roles)", java.util.UUID.class)
            .setParameter(
                "roles",
                java.util.List.of(
                    com.hungthinh.hungthinh.models.entities.enums.UserRole.ADMIN,
                    com.hungthinh.hungthinh.models.entities.enums.UserRole.MANAGER))
            .getResultList());
    updates.changed(recipients);
    return result;
  }

  private java.util.List<java.util.UUID> recipientIds(java.util.UUID id) {
    return em.createQuery(
            "select r.resident.id from NotificationRecipient r where r.notification.id=:id",
            java.util.UUID.class)
        .setParameter("id", id)
        .getResultList();
  }
}
