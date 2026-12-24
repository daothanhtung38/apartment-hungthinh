package com.hungthinh.hungthinh.models.entities.bases;


import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "vote_records", uniqueConstraints = {
        @UniqueConstraint(name = "uk_vote_voter", columnNames = {"vote_id", "voter_id"}),
        @UniqueConstraint(name = "uk_vote_apartment", columnNames = {"vote_id", "apartment_id"})
})
@Data
@EqualsAndHashCode(callSuper = true)
public class VoteRecord extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vote_id", nullable = false)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private Vote vote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voter_id", nullable = false)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private User voter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "apartment_id", nullable = false)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private Apartment apartment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selected_option_id")
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private VoteOption selectedOption;

    @Column(name = "vote_value", length = 10) // YES/NO for boolean votes
    private String voteValue;

    // One record is one ballot; all selected options are stored in this join table.
    @ManyToMany
    @JoinTable(name = "vote_record_options",
            joinColumns = @JoinColumn(name = "vote_record_id", nullable = false),
            inverseJoinColumns = @JoinColumn(name = "option_id", nullable = false),
            uniqueConstraints = @UniqueConstraint(name = "uk_vote_record_option", columnNames = {"vote_record_id", "option_id"}))
    @OrderBy("displayOrder ASC, id ASC")
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private Set<VoteOption> selectedOptions = new LinkedHashSet<>();
}
