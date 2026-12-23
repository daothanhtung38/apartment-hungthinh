package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Maintenance;
import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface MaintenanceRepository extends JpaRepository<Maintenance, UUID> {

    List<Maintenance> findByStatusAndCompletedDateGreaterThanEqualAndCompletedDateLessThan(
            MaintenanceStatus status, LocalDate start, LocalDate end);
}
