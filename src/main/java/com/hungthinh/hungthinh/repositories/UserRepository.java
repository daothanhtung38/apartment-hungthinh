package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;
import java.util.Collection;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<User>, UserLockRepository {
    boolean existsByRole(UserRole role);
    @Query("""
            select distinct u from User u
            where u.role = :residentRole
              and (exists (select a.id from Apartment a
                           where a.id in :apartmentIds and a.owner.id = u.id)
                   or exists (select r.id from Resident r
                              where r.apartment.id in :apartmentIds and r.user.id = u.id))
            order by u.id
            """)
    List<User> findResidentsInApartments(@Param("apartmentIds") Collection<UUID> apartmentIds,
            @Param("residentRole") UserRole residentRole);
    List<User> findByRoleInOrderByUsernameAsc(Collection<UserRole> roles);
    List<User> findByRoleOrderByUsernameAsc(UserRole role);
    Optional<User> findByUsername(String name);
    boolean existsByUsername(String username);
}
