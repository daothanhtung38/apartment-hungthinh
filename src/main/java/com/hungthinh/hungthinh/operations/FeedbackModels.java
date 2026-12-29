package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.models.entities.bases.BaseEntity;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.*;

public final class FeedbackModels {
  private FeedbackModels() {}

  @Entity(name = "FeedbackPolicy")
  @Table(name = "feedback_policies")
  @Getter
  @Setter
  public static class Policy extends BaseEntity {
    @Column(name = "feedback_id", nullable = false, unique = true)
    private UUID feedbackId;

    @Column(nullable = false, length = 20)
    private String priority = "NORMAL";

    @Column(name = "due_at", nullable = false)
    private LocalDateTime dueAt;
  }

  @Entity(name = "FeedbackComment")
  @Table(
      name = "feedback_comments",
      indexes = @Index(name = "idx_comment_feedback", columnList = "feedback_id,create_time"))
  @Getter
  @Setter
  public static class Comment extends BaseEntity {
    @Column(name = "feedback_id", nullable = false)
    private UUID feedbackId;

    @Column(nullable = false, length = 50)
    private String author;

    @Column(nullable = false, length = 5000)
    private String content;
  }

  @Entity(name = "FeedbackAttachment")
  @Table(name = "feedback_attachments")
  @Getter
  @Setter
  public static class Attachment extends BaseEntity {
    @Column(name = "feedback_id", nullable = false)
    private UUID feedbackId;

    @Column(name = "object_key", nullable = false, unique = true, length = 100)
    private String objectKey;

    @Column(name = "file_name", nullable = false, length = 150)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 40)
    private String contentType;

    @Column(nullable = false)
    private long size;
  }
}
