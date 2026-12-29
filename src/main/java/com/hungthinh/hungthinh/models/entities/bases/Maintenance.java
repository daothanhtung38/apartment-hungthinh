package com.hungthinh.hungthinh.models.entities.bases;


import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDate;


@Entity
@Table(name = "maintenances")
@Data
@EqualsAndHashCode(callSuper = true)
public class Maintenance extends BaseEntity {

    // Snapshot at completion: moving a device must not move historical expenses.
    @Column(name = "allocated_block_id")
    private java.util.UUID allocatedBlockId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "device_id", nullable = false)
    private Device device;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "scheduled_date")
    private LocalDate scheduledDate;

    @Column(name = "completed_date")
    private LocalDate completedDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "technician_id")
    private User technician;

    @Column(name = "maintenance_type", length = 50)
    private String maintenanceType; // Định kỳ, Sửa chữa, Khẩn cấp, Thay thế

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private MaintenanceStatus status = MaintenanceStatus.SCHEDULED;

    // Restore the previous condition if an in-progress job is cancelled.
    @Enumerated(EnumType.STRING)
    @Column(name = "previous_device_status", length = 30)
    private DeviceStatus previousDeviceStatus;

    @Column(name = "cost", precision = 15, scale = 2)
    private BigDecimal cost;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;
}

