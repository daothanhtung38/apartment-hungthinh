package com.hungthinh.hungthinh.operations;

import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class AuditTrail {
  private final EntityManager em;
  private final JsonMapper json;

  @Transactional
  public void record(String action, Object target, Object before, Object after) {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    AuditEntry entry = new AuditEntry();
    entry.setActor(
        auth != null
                && auth.isAuthenticated()
                && !(auth
                    instanceof
                    org.springframework.security.authentication.AnonymousAuthenticationToken)
            ? auth.getName()
            : "SYSTEM");
    entry.setAction(action);
    entry.setTarget(target == null ? null : String.valueOf(target));
    entry.setBeforeValue(before == null ? null : json.writeValueAsString(before));
    entry.setAfterValue(after == null ? null : json.writeValueAsString(after));
    entry.setRequestId(MDC.get("requestId"));
    em.persist(entry);
  }
}
