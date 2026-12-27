package com.hungthinh.hungthinh.models.security;

import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.repositories.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
@RequiredArgsConstructor
public class AccessPolicy {
    private final UserRepository users;
    private final ResidentRepository residents;

    public User currentUser() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Vui lòng đăng nhập");
        }
        User user = users.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Tài khoản không hợp lệ"));
        if (user.getId() == null || user.getRole() == null) throw new AccessDeniedException("Tài khoản không hợp lệ");
        return user;
    }

    public User requireRoles(UserRole... roles) {
        User actor = currentUser();
        if (!Arrays.asList(roles).contains(actor.getRole())) throw new AccessDeniedException("Không có quyền thực hiện");
        return actor;
    }

    public void apartmentRead(Apartment apartment, UserRole... staffRoles) {
        User actor = currentUser();
        if (Arrays.asList(staffRoles).contains(actor.getRole())) return;
        if (actor.getRole() == UserRole.RESIDENT && apartment != null
                && ((apartment.getOwner() != null && Objects.equals(apartment.getOwner().getId(), actor.getId()))
                || residents.existsByUserIdAndApartmentId(actor.getId(), apartment.getId()))) return;
        throw new AccessDeniedException("Không có quyền truy cập dữ liệu căn hộ này");
    }
}
