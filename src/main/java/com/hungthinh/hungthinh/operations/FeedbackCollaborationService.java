package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.entities.bases.Feedback;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.operations.FeedbackModels.*;
import com.hungthinh.hungthinh.services.interfaces.IFeedbackService;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedbackCollaborationService {
  private final EntityManager em;
  private final AccessPolicy access;
  private final IFeedbackService feedbacks;
  private final PrivateObjectStorage storage;
  private final AuditTrail audit;
  private final Clock deviceClock;

  public record CommentInput(@NotBlank @Size(max = 5000) String content) {}

  public record PolicyInput(@NotBlank @Pattern(regexp = "NORMAL|HIGH|URGENT") String priority) {}

  public record AttachmentView(
      UUID id, String fileName, String contentType, long size, LocalDateTime createTime) {}

  public record ThreadView(
      String priority,
      LocalDateTime dueAt,
      boolean overdue,
      List<Comment> comments,
      List<AttachmentView> attachments) {}

  public ThreadView thread(UUID id) {
    var feedback = feedbacks.getFeedback(id).getData();
    var policies =
        em.createQuery("from FeedbackPolicy where feedbackId=:id", Policy.class)
            .setParameter("id", id)
            .getResultList();
    String priority = policies.isEmpty() ? "NORMAL" : policies.getFirst().getPriority();
    LocalDateTime due =
        policies.isEmpty()
            ? feedback.getCreateTime().plusHours(72)
            : policies.getFirst().getDueAt();
    var comments =
        em.createQuery(
                "from FeedbackComment where feedbackId=:id order by createTime desc,id",
                Comment.class)
            .setParameter("id", id)
            .setMaxResults(100)
            .getResultList();
    var attachments =
        em
            .createQuery(
                "from FeedbackAttachment where feedbackId=:id order by createTime,id",
                Attachment.class)
            .setParameter("id", id)
            .setMaxResults(10)
            .getResultList()
            .stream()
            .map(
                a ->
                    new AttachmentView(
                        a.getId(),
                        a.getFileName(),
                        a.getContentType(),
                        a.getSize(),
                        a.getCreateTime()))
            .toList();
    return new ThreadView(
        priority,
        due,
        !Set.of(FeedbackStatus.RESOLVED, FeedbackStatus.CLOSED).contains(feedback.getStatus())
            && due.isBefore(LocalDateTime.now(deviceClock)),
        comments,
        attachments);
  }

  @Transactional
  public UUID comment(UUID id, CommentInput input) {
    var user = access.currentUser();
    readOpenLocked(id);
    var comment = new Comment();
    comment.setFeedbackId(id);
    comment.setAuthor(user.getUsername());
    comment.setContent(input.content().trim());
    em.persist(comment);
    audit.record("feedback.comment", id, null, Map.of("commentId", comment.getId()));
    return comment.getId();
  }

  @Transactional
  public void priority(UUID id, PolicyInput input) {
    access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
    var feedback = readOpenLocked(id);
    var found =
        em.createQuery("from FeedbackPolicy where feedbackId=:id", Policy.class)
            .setParameter("id", id)
            .getResultList();
    var policy = found.isEmpty() ? new Policy() : found.getFirst();
    policy.setFeedbackId(id);
    policy.setPriority(input.priority());
    policy.setDueAt(feedback.getCreateTime().plusHours(slaHours(input.priority())));
    if (found.isEmpty()) em.persist(policy);
    audit.record(
        "feedback.priority",
        id,
        null,
        Map.of("priority", policy.getPriority(), "dueAt", policy.getDueAt()));
  }

  public static int slaHours(String priority) {
    return switch (priority) {
      case "URGENT" -> 4;
      case "HIGH" -> 24;
      case "NORMAL" -> 72;
      default -> throw new UserMessageException("Mức ưu tiên không hợp lệ");
    };
  }

  @Transactional
  public UUID upload(UUID id, MultipartFile file) {
    readOpenLocked(id);
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (java.io.IOException e) {
      throw new UserMessageException("Không thể đọc ảnh");
    }
    String type = imageType(bytes);
    long count =
        em.createQuery("select count(a) from FeedbackAttachment a where feedbackId=:id", Long.class)
            .setParameter("id", id)
            .getSingleResult();
    if (count >= 10) throw new UserMessageException("Tối đa 10 ảnh cho một phản ánh");
    String key = "feedback/" + UUID.randomUUID() + (type.equals("image/png") ? ".png" : ".jpg");
    storage.put(key, type, bytes);
    if (TransactionSynchronizationManager.isSynchronizationActive())
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
              if (status != STATUS_COMMITTED) storage.delete(key);
            }
          });
    var attachment = new Attachment();
    attachment.setFeedbackId(id);
    attachment.setObjectKey(key);
    attachment.setFileName("anh-phan-anh" + (type.equals("image/png") ? ".png" : ".jpg"));
    attachment.setContentType(type);
    attachment.setSize(bytes.length);
    em.persist(attachment);
    audit.record(
        "feedback.attachment",
        id,
        null,
        Map.of("attachmentId", attachment.getId(), "size", bytes.length));
    return attachment.getId();
  }

  public record Download(String contentType, String fileName, byte[] bytes) {}

  public Download download(UUID id) {
    var attachment = em.find(Attachment.class, id);
    if (attachment == null) throw new UserMessageException("Ảnh không tồn tại");
    feedbacks.getFeedback(attachment.getFeedbackId());
    return new Download(
        attachment.getContentType(),
        attachment.getFileName(),
        storage.get(attachment.getObjectKey()));
  }

  private Feedback readOpenLocked(UUID id) {
    feedbacks.getFeedback(id);
    var f = em.find(Feedback.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (f == null || f.getStatus() == FeedbackStatus.CLOSED)
      throw new UserMessageException("Phản ánh đã đóng hoặc không tồn tại");
    return f;
  }

  public static String imageType(byte[] bytes) {
    if (bytes == null || bytes.length < 8 || bytes.length > 5 * 1024 * 1024)
      throw new UserMessageException("Ảnh PNG/JPEG phải nhỏ hơn 5 MB");
    String type;
    if (bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e && bytes[3] == 0x47)
      type = "image/png";
    else if (bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xd8 && bytes[2] == (byte) 0xff)
      type = "image/jpeg";
    else throw new UserMessageException("Chỉ hỗ trợ ảnh PNG/JPEG");
    try (var stream =
        javax.imageio.ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(bytes))) {
      var readers = javax.imageio.ImageIO.getImageReaders(stream);
      if (!readers.hasNext()) throw new UserMessageException("Ảnh không hợp lệ");
      var reader = readers.next();
      try {
        reader.setInput(stream);
        long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
        if (pixels <= 0 || pixels > 30_000_000) throw new UserMessageException("Ảnh quá lớn");
      } finally {
        reader.dispose();
      }
    } catch (java.io.IOException | IllegalArgumentException e) {
      throw new UserMessageException("Ảnh không hợp lệ");
    }
    return type;
  }
}
