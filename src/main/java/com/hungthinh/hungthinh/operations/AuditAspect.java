package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.global.ApiResult;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Explicit allowlist: no request bodies, passwords, tokens or bank credentials are serialized. */
@Aspect
@Component
@Order(10)
@RequiredArgsConstructor
public class AuditAspect {
  private final AuditTrail audit;
  private final AuditSnapshots snapshots;
  private static final Set<String> METHODS =
      Set.of(
          "createInvoice",
          "createBulkInvoice",
          "updateInvoice",
          "cancelInvoice",
          "processInvoicePayment",
          "updateOwner",
          "transferOwnership",
          "transfer",
          "updateApartments",
          "updateUser",
          "deleteUser",
          "assignFeedback",
          "updateResponse",
          "updateStatus",
          "assignMaintenance",
          "assignTechnician",
          "updateMaintenance",
          "updateCost",
          "receive");

  @Around("execution(public * com.hungthinh.hungthinh.services.implement.*.*(..))")
  public Object around(ProceedingJoinPoint call) throws Throwable {
    String method = call.getSignature().getName();
    if (!METHODS.contains(method)) return call.proceed();
    String service = call.getTarget().getClass().getSimpleName();
    Object[] args = call.getArgs();
    Object target = args.length == 0 ? null : args[0];
    if (target instanceof com.hungthinh.hungthinh.models.dtos.payment.SePayWebhookRequest r)
      target = String.valueOf(r.id());
    Map<String, Object> before = snapshots.capture(service, target);
    Object result = call.proceed();
    if (result instanceof ApiResult<?> r && !r.isStatus()) return result;
    if (!(target instanceof UUID) && !(target instanceof String)) target = null;
    if (result instanceof ApiResult<?> r && r.getData() instanceof UUID id) target = id;
    Map<String, Object> updated = snapshots.capture(service, target);
    audit.record(service + "." + method, target, before, updated);
    return result;
  }
}
