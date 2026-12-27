package com.hungthinh.hungthinh.models.entities.bases;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "apartment_ownership_history") @Getter @Setter
public class ApartmentOwnershipHistory extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(nullable = false)
    private Apartment apartment;
    @ManyToOne(fetch = FetchType.LAZY)
    private User previousOwner;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(nullable = false)
    private User newOwner;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(nullable = false)
    private User changedBy;
}
