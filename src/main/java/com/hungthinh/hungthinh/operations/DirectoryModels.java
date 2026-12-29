package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.models.entities.bases.BaseEntity;
import jakarta.persistence.*;
import java.util.UUID;
import lombok.*;

public final class DirectoryModels {
  private DirectoryModels() {}

  @Entity(name = "Building")
  @Table(name = "buildings")
  @Getter
  @Setter
  public static class Building extends BaseEntity {
    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(length = 300)
    private String address;
  }

  @Entity(name = "BuildingBlock")
  @Table(
      name = "building_blocks",
      uniqueConstraints = @UniqueConstraint(columnNames = {"building_id", "code"}))
  @Getter
  @Setter
  public static class BuildingBlock extends BaseEntity {
    @Column(name = "building_id", nullable = false)
    private UUID buildingId;

    @Column(nullable = false, unique = true, length = 10)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;
  }
}
