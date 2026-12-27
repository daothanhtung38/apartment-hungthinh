package com.hungthinh.hungthinh.repositories;
import com.hungthinh.hungthinh.models.entities.bases.User;
import jakarta.persistence.*;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserLockRepositoryTest {
    @Test void staleAuthenticationStateIsReloadedUnderWriteLock() {
        EntityManager em=mock(EntityManager.class);
        User cached=new User(); cached.setId(UUID.randomUUID()); cached.setPassword("old-hash");
        when(em.find(User.class,cached.getId(),LockModeType.PESSIMISTIC_WRITE)).thenReturn(cached);
        doAnswer(call -> { cached.setPassword("committed-new-hash"); cached.setTokenVersion(2); return null; })
                .when(em).refresh(cached,LockModeType.PESSIMISTIC_WRITE);
        User locked=new UserLockRepositoryImpl(em).lockById(cached.getId()).orElseThrow();
        assertEquals("committed-new-hash",locked.getPassword()); assertEquals(2,locked.getTokenVersion());
        var sequence=inOrder(em);
        sequence.verify(em).find(User.class,cached.getId(),LockModeType.PESSIMISTIC_WRITE);
        sequence.verify(em).refresh(cached,LockModeType.PESSIMISTIC_WRITE);
    }
}
