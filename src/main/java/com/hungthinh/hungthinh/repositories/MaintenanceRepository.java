package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Maintenance;
import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MaintenanceRepository extends JpaRepository<Maintenance, UUID> {

    @EntityGraph(attributePaths = "device")
    List<Maintenance> findByStatusAndCompletedDateGreaterThanEqualAndCompletedDateLessThan(
            MaintenanceStatus status, LocalDate start, LocalDate end);

    @Query(value = "select id from building_blocks where code = :code", nativeQuery = true)
    Optional<UUID> findNormalizedBlockId(@Param("code") String code);

    boolean existsByDeviceId(UUID deviceId);

    @EntityGraph(attributePaths = {"device", "technician"})
    @Query("select m from Maintenance m where m.id = :id")
    Optional<Maintenance> findWithDetailsById(@Param("id") UUID id);

    @Query("select m.device.id from Maintenance m where m.id = :id")
    Optional<UUID> findDeviceIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Maintenance m where m.id = :id")
    Optional<Maintenance> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByDeviceIdAndStatusAndIdNot(UUID deviceId, MaintenanceStatus status, UUID id);

    @EntityGraph(attributePaths = {"device", "technician"})
    @Query("""
            select m from Maintenance m left join m.technician t
            where (:deviceId is null or m.device.id = :deviceId)
              and (:technicianId is null or t.id = :technicianId)
              and (:status is null or m.status = :status)
              and (:fromDate is null or m.scheduledDate >= :fromDate)
              and (:toDate is null or m.scheduledDate <= :toDate)
            order by m.scheduledDate, m.id
            """)
    List<Maintenance> search(
            @Param("deviceId") UUID deviceId,
            @Param("technicianId") UUID technicianId,
            @Param("status") MaintenanceStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);
}
