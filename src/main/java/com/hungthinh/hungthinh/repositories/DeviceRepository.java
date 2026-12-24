package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Device;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<Device, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Device d where d.id = :id")
    Optional<Device> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByDeviceCodeIgnoreCase(String deviceCode);

    @Query("""
        select d from Device d
        where (:deviceType is null
                or lower(d.deviceType) = lower(:deviceType))
          and (:location is null
                or locate(lower(:location), lower(d.location)) > 0)
          and (:status is null or d.status = :status)
        order by d.deviceCode
        """)
    List<Device> search(
            @Param("deviceType") String deviceType,
            @Param("location") String location,
            @Param("status") DeviceStatus status
    );

    List<Device> findByWarrantyExpiryLessThanEqualAndStatusNot(
            LocalDate endDate,
            DeviceStatus excludedStatus
    );

    @Query("""
        select d from Device d
        where d.status not in :excludedStatuses
          and d.maintenanceCycleDays > 0
          and (
                d.lastMaintenanceDate is not null
                or d.installationDate is not null
              )
        """)
    List<Device> findMaintenanceAlertCandidates(
            @Param("excludedStatuses")
            Collection<DeviceStatus> excludedStatuses
    );
}
