package com.hungthinh.hungthinh.operations;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Scalar reads must not pre-load stale entities into the business transaction's first-level cache.
 */
@Component
@RequiredArgsConstructor
public class AuditSnapshots {
  private final JdbcTemplate jdbc;

  public Map<String, Object> capture(String service, Object target) {
    if (!(target instanceof UUID) && !(target instanceof String)) return null;
    String table, columns;
    switch (service) {
      case "InvoiceService", "PaymentService" -> {
        table = "invoices";
        columns =
            "id,invoice_number,status,total_amount,management_fee,water_fee,electricity_fee,parking_fee,other_fee,due_date,(select"
                + " coalesce(sum(p.amount),0) from payments p where p.invoice_id=t.id) as"
                + " paid_amount";
      }
      case "ApartmentService" -> {
        table = "apartments";
        columns = "id,apartment_number,owner_id,status,block,building_block_id";
      }
      case "UserService" -> {
        table = "users";
        columns = "id,username,role";
      }
      case "FeedbackService" -> {
        table = "feedbacks";
        columns = "id,status,assigned_to,response";
      }
      case "MaintenanceService" -> {
        table = "maintenances";
        columns = "id,status,technician_id,cost,completed_date,allocated_block_id";
      }
      case "SePayService" -> {
        table = "sepay_webhook_events";
        columns = "id,provider_transaction_id,status,transfer_amount,invoice_id,reason";
      }
      default -> {
        return null;
      }
    }
    String key = "id";
    Object parameter = target;
    if (target instanceof String) {
      if (table.equals("invoices")) key = "invoice_number";
      else if (table.equals("sepay_webhook_events")) {
        key = "provider_transaction_id";
        try {
          parameter = Long.valueOf((String) target);
        } catch (NumberFormatException e) {
          return null;
        }
      } else return null;
    }
    var rows =
        jdbc.queryForList(
            "select " + columns + " from " + table + " t where t." + key + "=?", parameter);
    if (rows.isEmpty()) return null;
    Map<String, Object> result = new TreeMap<>(rows.getFirst());
    result.replaceAll(
        (name, value) ->
            value instanceof java.sql.Timestamp time
                ? time.toLocalDateTime().toString()
                : value instanceof java.sql.Date date ? date.toLocalDate().toString() : value);
    return result;
  }
}
