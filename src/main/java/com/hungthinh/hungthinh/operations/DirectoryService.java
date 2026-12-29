package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.operations.DirectoryModels.*;
import com.hungthinh.hungthinh.redis.InvalidateCaches;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DirectoryService {
  private final EntityManager em;
  private final AccessPolicy access;
  private final AuditTrail audit;

  public record BuildingInput(
      @NotBlank @Size(max = 100) String name, @Size(max = 300) String address) {}

  public record BlockInput(
      @NotNull UUID buildingId,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,10}") String code,
      @NotBlank @Size(max = 100) String name) {}

  public List<Building> buildings() {
    access.requireRoles(UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
    return em.createQuery("from Building order by name", Building.class)
        .setMaxResults(1000)
        .getResultList();
  }

  public List<BuildingBlock> blocks() {
    access.requireRoles(UserRole.ADMIN, UserRole.MANAGER, UserRole.ACCOUNTANT);
    return em.createQuery("from BuildingBlock order by code", BuildingBlock.class)
        .setMaxResults(1000)
        .getResultList();
  }

  @Transactional
  public UUID createBuilding(BuildingInput input) {
    access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
    var b = new Building();
    b.setName(input.name().trim());
    b.setAddress(input.address());
    em.persist(b);
    audit.record("building.create", b.getId(), null, Map.of("name", b.getName()));
    return b.getId();
  }

  @Transactional
  public UUID createBlock(BlockInput input) {
    access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
    if (em.find(Building.class, input.buildingId()) == null)
      throw new UserMessageException("Tòa nhà không tồn tại");
    var b = new BuildingBlock();
    b.setBuildingId(input.buildingId());
    b.setCode(input.code().toUpperCase(Locale.ROOT));
    b.setName(input.name().trim());
    em.persist(b);
    audit.record("block.create", b.getId(), null, Map.of("code", b.getCode()));
    return b.getId();
  }

  @Transactional
  @InvalidateCaches({"apartments", "financial"})
  public void assignBlock(UUID blockId, UUID apartmentId, UUID deviceId) {
    access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
    var block = em.find(BuildingBlock.class, blockId);
    if (block == null) throw new UserMessageException("Block không tồn tại");
    if ((apartmentId == null) == (deviceId == null))
      throw new UserMessageException("Chọn đúng một căn hộ hoặc thiết bị");
    if (apartmentId != null) {
      var a = em.find(Apartment.class, apartmentId, LockModeType.PESSIMISTIC_WRITE);
      if (a == null) throw new UserMessageException("Căn hộ không tồn tại");
      a.setBlock(block.getCode());
      a.setBuildingBlockId(blockId);
    } else {
      var d = em.find(Device.class, deviceId, LockModeType.PESSIMISTIC_WRITE);
      if (d == null) throw new UserMessageException("Thiết bị không tồn tại");
      d.setBuildingBlockId(blockId);
    }
    audit.record(
        "block.assign",
        apartmentId == null ? deviceId : apartmentId,
        null,
        Map.of("blockId", blockId));
  }

  @Transactional
  @InvalidateCaches({"financial"})
  public void allocateMaintenance(UUID id, UUID blockId, String reason) {
    access.requireRoles(UserRole.ADMIN, UserRole.MANAGER);
    if (reason == null || reason.trim().length() < 5 || reason.length() > 300)
      throw new UserMessageException("Nhập lý do phân bổ từ 5 đến 300 ký tự");
    if (em.find(BuildingBlock.class, blockId) == null)
      throw new UserMessageException("Block không tồn tại");
    var job = em.find(Maintenance.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (job == null || job.getStatus() != MaintenanceStatus.COMPLETED)
      throw new UserMessageException("Chỉ phân bổ công việc đã hoàn thành");
    if (job.getAllocatedBlockId() != null) {
      if (blockId.equals(job.getAllocatedBlockId())) return;
      throw new UserMessageException("Công việc đã được phân bổ; không thể chuyển chi phí lịch sử");
    }
    job.setAllocatedBlockId(blockId);
    audit.record(
        "maintenance.allocate", id, null, Map.of("blockId", blockId, "reason", reason.trim()));
  }

  public List<Map<String, Object>> expenses(int year, int month) {
    access.requireRoles(UserRole.ADMIN, UserRole.ACCOUNTANT);
    LocalDate from;
    try {
      from = LocalDate.of(year, month, 1);
    } catch (DateTimeException e) {
      throw new UserMessageException("Kỳ báo cáo không hợp lệ");
    }
    return em
        .createQuery(
            "select m.allocatedBlockId, case when count(m.cost)=count(m.id) then sum(m.cost) else"
                + " null end from Maintenance m where m.status=:status and m.completedDate>=:from"
                + " and m.completedDate<:until group by m.allocatedBlockId",
            Object[].class)
        .setParameter("status", MaintenanceStatus.COMPLETED)
        .setParameter("from", from)
        .setParameter("until", from.plusMonths(1))
        .getResultList()
        .stream()
        .map(
            row -> {
              Map<String, Object> item = new LinkedHashMap<>();
              item.put("blockId", row[0]);
              item.put("cost", row[1]);
              return item;
            })
        .toList();
  }
}
