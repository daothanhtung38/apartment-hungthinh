package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.models.entities.bases.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(
    name = "audit_entries",
    indexes = @Index(name = "idx_audit_created", columnList = "create_time"))
@Getter
@Setter
public class AuditEntry extends BaseEntity {
  @Column(nullable = false, length = 100)
  private String actor;

  @Column(nullable = false, length = 120)
  private String action;

  @Column(length = 100)
  private String target;

  @Column(name = "before_value", columnDefinition = "text")
  private String beforeValue;

  @Column(name = "after_value", columnDefinition = "text")
  private String afterValue;

  @Column(name = "request_id", length = 64)
  private String requestId;
}
