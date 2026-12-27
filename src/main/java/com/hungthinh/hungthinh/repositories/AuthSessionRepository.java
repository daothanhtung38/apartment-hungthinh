package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.AuthSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSession s where s.id = :id")
    Optional<AuthSession> lockById(@Param("id") UUID id);
    boolean existsByIdAndUserIdAndRevokedFalseAndExpiresAtAfter(UUID id, UUID userId, Instant now);
    @Modifying
    @Query("update AuthSession s set s.revoked = true where s.user.id = :userId")
    int revokeAll(@Param("userId") UUID userId);
}
