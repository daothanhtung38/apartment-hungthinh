package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.models.dtos.feedback.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Order(20)
@RequiredArgsConstructor
public class FeedbackHistoryAspect {
  private final EntityManager em;
  private final AccessPolicy access;

  @AfterReturning(
      "execution(public *"
          + " com.hungthinh.hungthinh.services.implement.FeedbackService.updateResponse(..)) ||"
          + " execution(public *"
          + " com.hungthinh.hungthinh.services.implement.FeedbackService.updateStatus(..))")
  public void response(JoinPoint call) {
    Object request = call.getArgs()[1];
    String text =
        request instanceof FeedbackResponseRequest r
            ? r.getResponse()
            : request instanceof FeedbackStatusUpdateRequest r ? r.getResponse() : null;
    if (text == null || text.isBlank()) return;
    var comment = new FeedbackModels.Comment();
    comment.setFeedbackId((UUID) call.getArgs()[0]);
    comment.setAuthor(access.currentUser().getUsername());
    comment.setContent(text.trim());
    em.persist(comment);
  }
}
