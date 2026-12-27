package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface ApartmentRepository extends JpaRepository<Apartment, UUID>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Apartment> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Apartment a where a.id = :id")
    Optional<Apartment> lockById(@Param("id") UUID id);
    @Query("""
            select a from Apartment a left join a.owner owner
            where owner.id = :userId
               or exists (select r.id from Resident r where r.apartment = a and r.user.id = :userId)
            order by a.block, a.floor, a.apartmentNumber
            """)
    List<Apartment> findVotingApartments(@Param("userId") UUID userId);
    List<Apartment> findByBlockIgnoreCase(String block);
    List<Apartment> findByFloor(Integer floor);
    List<Apartment> findByFloorAndBlockIgnoreCase(Integer floor, String block);
    Optional<Apartment> findByApartmentNumber(String apartmentNumber);

    boolean existsByApartmentNumber(String apartmentNumber);
    Optional<Apartment> findByOwnerId(UUID ownerId);
}
