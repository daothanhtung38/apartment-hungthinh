package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.User;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@RequiredArgsConstructor
public class UserLockRepositoryImpl implements UserLockRepository {
    private final EntityManager entityManager;

    @Override @Transactional
    public Optional<User> lockById(UUID id) {
        User user = entityManager.find(User.class, id, LockModeType.PESSIMISTIC_WRITE);
        // Authentication may have loaded this user earlier into the first-level cache.
        // A lock alone does not refresh that cached password/version after waiting.
        if (user != null) entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        return Optional.ofNullable(user);
    }
}
