package com.jalsetu.cleanup;

import com.jalsetu.auth.User;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity @Table(name="reward_transactions", uniqueConstraints=@UniqueConstraint(name="uq_reward_contribution", columnNames="contribution_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RewardTransaction {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional=false, fetch=FetchType.LAZY) @JoinColumn(name="citizen_id", nullable=false) private User citizen;
    @OneToOne(optional=false, fetch=FetchType.LAZY) @JoinColumn(name="contribution_id", nullable=false, unique=true) private CleanupContribution contribution;
    @Column(nullable=false) private Integer credits;
    @Column(nullable=false, length=255) private String description;
    @Column(name="created_at", nullable=false, updatable=false) @Builder.Default private Instant createdAt=Instant.now();
}
