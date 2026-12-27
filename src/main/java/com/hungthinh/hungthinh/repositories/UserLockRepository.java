package com.hungthinh.hungthinh.repositories;
import com.hungthinh.hungthinh.models.entities.bases.User;
import java.util.*;
public interface UserLockRepository {
    Optional<User> lockById(UUID id);
}
