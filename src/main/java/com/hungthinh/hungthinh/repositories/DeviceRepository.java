package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Device;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Sort;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.ArrayList;

public interface DeviceRepository extends JpaRepository<Device, UUID>, JpaSpecificationExecutor<Device> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Device d where d.id = :id")
    Optional<Device> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByDeviceCodeIgnoreCase(String deviceCode);

    default List<Device> search(String deviceType, String location, DeviceStatus status) {
        // Do not bind absent filters: PostgreSQL cannot infer lower(null)'s parameter type.
        Specification<Device> specification = (root, query, builder) -> {
            var predicates = new ArrayList<Predicate>();
            if (deviceType != null) {
                predicates.add(builder.equal(builder.lower(root.get("deviceType")),
                        builder.lower(builder.literal(deviceType))));
            }
            if (location != null) {
                predicates.add(builder.greaterThan(builder.locate(builder.lower(root.get("location")),
                        builder.lower(builder.literal(location))), 0));
            }
            if (status != null) predicates.add(builder.equal(root.get("status"), status));
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        return findAll(specification, Sort.by("deviceCode", "id"));
    }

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
