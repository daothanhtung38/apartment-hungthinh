package com.hungthinh.hungthinh.repositories;
import com.hungthinh.hungthinh.models.entities.bases.ApartmentOwnershipHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface ApartmentOwnershipHistoryRepository extends JpaRepository<ApartmentOwnershipHistory, UUID> {}
