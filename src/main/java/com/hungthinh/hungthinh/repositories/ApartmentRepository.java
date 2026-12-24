package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface ApartmentRepository extends JpaRepository<Apartment, UUID> {
    List<Apartment> findByBlockIgnoreCase(String block);
    List<Apartment> findByFloor(Integer floor);
    List<Apartment> findByFloorAndBlockIgnoreCase(Integer floor, String block);
    Optional<Apartment> findByApartmentNumber(String apartmentNumber);

    boolean existsByApartmentNumber(String apartmentNumber);
    Optional<Apartment> findByOwnerId(UUID ownerId);
}
