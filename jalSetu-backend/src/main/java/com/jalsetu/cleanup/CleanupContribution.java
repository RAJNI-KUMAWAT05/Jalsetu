package com.jalsetu.cleanup;

import com.jalsetu.auth.User;
import com.jalsetu.common.AuditEntity;
import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name="cleanup_contributions") @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CleanupContribution extends AuditEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional=false, fetch=FetchType.LAZY) @JoinColumn(name="citizen_id", nullable=false) private User citizen;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="reviewed_by_id") private User reviewedBy;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="assigned_officer_id") private User assignedOfficer;
    @Column(nullable=false, length=2000) private String description;
    @Column(name="location_text", nullable=false, length=255) private String locationText;
    @Column(nullable=false) private Double latitude;
    @Column(nullable=false) private Double longitude;
    @Column(nullable=false, length=20) @Builder.Default private String status="PENDING";
    @Column(name="review_notes", length=1000) private String reviewNotes;
    @Column(name="reviewed_at") private java.time.Instant reviewedAt;
    @Column(name="credits_awarded", nullable=false) @Builder.Default private Integer creditsAwarded=0;
}
