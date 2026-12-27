package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.entities.bases.*;
import jakarta.persistence.criteria.*;
import org.springframework.data.domain.*;
import java.util.*;

public final class QuerySupport {
    private QuerySupport() {}

    public static Pageable page(Pageable requested, String... allowedSorts) {
        if (requested == null || requested.isUnpaged()) requested = PageRequest.of(0, 20);
        if (requested.getPageNumber() < 0 || requested.getPageNumber() > 100000 || requested.getPageSize() > 100) {
            throw new UserMessageException("Trang không hợp lệ; kích thước trang từ 1 đến 100");
        }
        Set<String> allowed = Set.of(allowedSorts);
        for (Sort.Order order : requested.getSort()) {
            if (!allowed.contains(order.getProperty())) throw new UserMessageException("Trường sắp xếp không hợp lệ: " + order.getProperty());
        }
        Sort sort = requested.getSort().isSorted() ? requested.getSort() : Sort.by(Sort.Direction.DESC, "lastModifiedTime");
        if (sort.getOrderFor("id") == null) sort = sort.and(Sort.by("id"));
        return PageRequest.of(requested.getPageNumber(), requested.getPageSize(), sort);
    }

    public static String text(String q) {
        if (q == null || q.isBlank()) return null;
        if (q.length() > 200) throw new UserMessageException("Từ khóa tối đa 200 ký tự");
        return "%" + q.trim().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    public static Predicate membership(Path<Apartment> apartment, CommonAbstractCriteria query, CriteriaBuilder cb, UUID actorId) {
        Subquery<UUID> membership = query.subquery(UUID.class);
        Root<Resident> resident = membership.from(Resident.class);
        membership.select(resident.get("id")).where(cb.equal(resident.get("apartment").get("id"), apartment.get("id")),
                cb.equal(resident.get("user").get("id"), actorId));
        return cb.or(cb.equal(apartment.get("owner").get("id"), actorId), cb.exists(membership));
    }
}
