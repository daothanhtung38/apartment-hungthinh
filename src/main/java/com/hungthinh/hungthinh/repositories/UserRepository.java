package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    List<User> findByRoleOrderByUsernameAsc(UserRole role);
    Optional<User> findByUsername(String name);
    boolean existsByUsername(String username);
}
