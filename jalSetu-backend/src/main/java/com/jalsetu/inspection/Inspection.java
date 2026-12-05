package com.jalsetu.inspection;

import com.jalsetu.auth.User;
import com.jalsetu.common.AuditEntity;
import com.jalsetu.common.Enums.InspectionStatus;
import com.jalsetu.common.Enums.Priority;
import com.jalsetu.common.Enums.Severity;
import com.jalsetu.report.PollutionReport;
import com.jalsetu.waterbody.WaterBody;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "inspections")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Inspection extends AuditEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "inspection_code", nullable = false, unique = true, length = 30)
    private String inspectionCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id")
    private PollutionReport report;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "water_body_id")
    private WaterBody waterBody;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assigned_officer_id", nullable = false)
    private User assignedOfficer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", nullable = false)
    private User createdBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Priority priority = Priority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private InspectionStatus status = InspectionStatus.ASSIGNED;

    private Instant deadline;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(columnDefinition = "TEXT")
    private String instructions;

    @Column(name = "review_notes", columnDefinition = "TEXT")
    private String reviewNotes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_id")
    private User reviewedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(columnDefinition = "TEXT")
    private String findings;

    @Column(name = "recommended_action", columnDefinition = "TEXT")
    private String recommendedAction;

    private Double latitude;
    private Double longitude;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "started_at")
    private Instant startedAt;
    @Column(name = "findings_submitted_at")
    private Instant findingsSubmittedAt;
    @Column(name = "inspection_at")
    private Instant inspectionAt;
    @Enumerated(EnumType.STRING)
    @Column(name = "observed_severity", length = 20)
    private Severity observedSeverity;
    @Column(name = "additional_observations", columnDefinition = "TEXT")
    private String additionalObservations;
    @Column(name = "corrective_action_required")
    private Boolean correctiveActionRequired;
    @Column(name = "resolution_justification", columnDefinition = "TEXT")
    private String resolutionJustification;
}
