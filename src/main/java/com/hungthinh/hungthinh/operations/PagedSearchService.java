package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.*;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.global.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import jakarta.persistence.*;
import jakarta.persistence.criteria.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.hibernate.query.criteria.JpaCriteriaQuery;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PagedSearchService {
  private final EntityManager em;
  private final AccessPolicy access;
  private final com.hungthinh.hungthinh.services.implement.DeviceService devices;
  private final FeedbackMapper feedbacks;
  private final NotificationMapper notifications;
  private final EventMapper events;

  public PageResponse<Object> search(String kind, Map<String, String> filters, Pageable requested) {
    if (requested.getOffset() > Integer.MAX_VALUE)
      throw new UserMessageException("Trang vượt giới hạn");
    var actor = access.currentUser();
    boolean management = actor.getRole() == UserRole.ADMIN || actor.getRole() == UserRole.MANAGER;
    Class<?> type =
        switch (kind) {
          case "devices" -> Device.class;
          case "feedbacks" -> Feedback.class;
          case "notifications", "me" -> Notification.class;
          case "events" -> Event.class;
          default -> throw new UserMessageException("Danh sách không hợp lệ");
        };
    if (kind.equals("devices"))
      access.requireRoles(UserRole.ADMIN, UserRole.MANAGER, UserRole.TECHNICIAN);
    if (kind.equals("notifications") && !management)
      throw new AccessDeniedException("Không có quyền quản lý thông báo");
    if (kind.equals("me")) access.requireRoles(UserRole.RESIDENT);
    var cb = em.getCriteriaBuilder();
    JpaCriteriaQuery<?> query = (JpaCriteriaQuery<?>) cb.createQuery(type);
    var root = query.from(type);
    var predicates = new ArrayList<Predicate>();
    String keyword = filters.get("q");
    if (keyword != null && !keyword.isBlank()) {
      if (keyword.length() > 200) throw new UserMessageException("Từ khóa tối đa 200 ký tự");
      String pattern =
          "%"
              + keyword
                  .trim()
                  .toLowerCase(Locale.ROOT)
                  .replace("\\", "\\\\")
                  .replace("%", "\\%")
                  .replace("_", "\\_")
              + "%";
      var texts =
          kind.equals("devices")
              ? List.of("deviceName", "deviceCode", "deviceType", "location")
              : List.of(
                  "title",
                  type == Feedback.class || type == Notification.class ? "content" : "description");
      predicates.add(
          cb.or(
              texts.stream()
                  .map(field -> cb.like(cb.lower(root.get(field)), pattern, '\\'))
                  .toArray(Predicate[]::new)));
    }
    if (type == Feedback.class) {
      if (actor.getRole() == UserRole.RESIDENT)
        predicates.add(cb.equal(root.get("resident").get("id"), actor.getId()));
      else if (!management)
        predicates.add(cb.equal(root.get("assignedTo").get("id"), actor.getId()));
      equal(filters, "category", root, cb, predicates, null);
      equal(filters, "apartmentNumber", root.get("apartment"), cb, predicates, null);
    }
    if (kind.equals("me")) {
      var sq = query.subquery(UUID.class);
      var delivery = sq.from(NotificationRecipient.class);
      sq.select(delivery.get("id"))
          .where(
              cb.equal(delivery.get("notification"), root),
              cb.equal(delivery.get("resident").get("id"), actor.getId()));
      predicates.add(cb.exists(sq));
    }
    if (type == Event.class) {
      if (!management) {
        if ("false".equals(filters.get("isPublic")))
          throw new AccessDeniedException("Không có quyền xem sự kiện nội bộ");
        predicates.add(cb.isTrue(root.get("isPublic")));
      } else if (filters.containsKey("isPublic")) {
        if (!Set.of("true", "false").contains(filters.get("isPublic")))
          throw new UserMessageException("Quyền công khai không hợp lệ");
        predicates.add(
            cb.equal(root.get("isPublic"), Boolean.parseBoolean(filters.get("isPublic"))));
      }
      equal(filters, "eventType", root, cb, predicates, null);
    }
    if (type == Device.class) {
      equal(filters, "deviceType", root, cb, predicates, null);
      equal(filters, "location", root, cb, predicates, null);
    }
    if (type == Notification.class) {
      equal(filters, "priority", root, cb, predicates, Priority.class);
      equal(filters, "targetType", root, cb, predicates, TargetType.class);
    } else if (type != Event.class)
      equal(
          filters,
          "status",
          root,
          cb,
          predicates,
          type == Device.class ? DeviceStatus.class : FeedbackStatus.class);
    String dateField =
        type == Notification.class ? "sendTime" : type == Event.class ? "startTime" : "createTime";
    try {
      String from = filters.get(type == Event.class ? "fromTime" : "fromDate"),
          to = filters.get(type == Event.class ? "toTime" : "toDate");
      LocalDateTime start =
          from == null || from.isBlank()
              ? null
              : type == Event.class
                  ? LocalDateTime.parse(from)
                  : LocalDate.parse(from).atStartOfDay();
      LocalDateTime end =
          to == null || to.isBlank()
              ? null
              : type == Event.class
                  ? LocalDateTime.parse(to)
                  : LocalDate.parse(to).plusDays(1).atStartOfDay();
      if (start != null && end != null && start.isAfter(end))
        throw new UserMessageException("Khoảng thời gian không hợp lệ");
      if (start != null)
        predicates.add(
            cb.greaterThanOrEqualTo(
                type == Event.class
                    ? cb.coalesce(root.<LocalDateTime>get("endTime"), root.get("startTime"))
                    : root.get(dateField),
                start));
      if (end != null)
        predicates.add(
            type == Event.class
                ? cb.lessThanOrEqualTo(root.get(dateField), end)
                : cb.lessThan(root.get(dateField), end));
    } catch (DateTimeException e) {
      throw new UserMessageException("Ngày lọc không hợp lệ");
    }
    query.where(predicates.toArray(Predicate[]::new));
    long total = em.createQuery(query.createCountQuery()).getSingleResult();
    Set<String> allowed =
        type == Device.class
            ? Set.of("deviceCode", "deviceName", "createTime")
            : Set.copyOf(List.of("title", dateField, "createTime"));
    var sort =
        requested.getSort().stream()
            .filter(order -> allowed.contains(order.getProperty()))
            .map(
                order ->
                    order.isAscending()
                        ? cb.asc(root.get(order.getProperty()))
                        : cb.desc(root.get(order.getProperty())))
            .toList();
    var orders = new ArrayList<Order>(sort);
    if (orders.isEmpty()) orders.add(cb.desc(root.get(dateField)));
    orders.add(cb.asc(root.get("id")));
    query.orderBy(orders);
    if (type == Feedback.class) {
      root.fetch("resident", JoinType.LEFT);
      root.fetch("apartment", JoinType.LEFT);
      root.fetch("assignedTo", JoinType.LEFT);
    } else if (type == Notification.class) root.fetch("sender", JoinType.LEFT);
    else if (type == Event.class) root.fetch("createdBy", JoinType.LEFT);
    var page = PageRequest.of(requested.getPageNumber(), Math.min(100, requested.getPageSize()));
    List<Object> content =
        em
            .createQuery(query)
            .setFirstResult(Math.toIntExact(page.getOffset()))
            .setMaxResults(page.getPageSize())
            .getResultList()
            .stream()
            .map(
                value ->
                    (Object)
                        (value instanceof Device d
                            ? devices.responseForList(d)
                            : value instanceof Feedback f
                                ? feedbacks.toResponse(f)
                                : value instanceof Notification n
                                    ? notifications.toResponse(n)
                                    : events.toResponse((Event) value)))
            .toList();
    return PageResponse.from(new PageImpl<>(content, page, total));
  }

  @SuppressWarnings({"rawtypes", "unchecked"})
  private void equal(
      Map<String, String> filters,
      String key,
      Path<?> root,
      CriteriaBuilder cb,
      List<Predicate> predicates,
      Class<? extends Enum> enumType) {
    String value = filters.get(key);
    if (value == null || value.isBlank()) return;
    try {
      predicates.add(
          cb.equal(root.get(key), enumType == null ? value : Enum.valueOf(enumType, value)));
    } catch (IllegalArgumentException e) {
      throw new UserMessageException("Bộ lọc " + key + " không hợp lệ");
    }
  }
}
