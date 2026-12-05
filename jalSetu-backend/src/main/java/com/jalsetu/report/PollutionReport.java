package com.jalsetu.report;

import com.jalsetu.auth.User;
import com.jalsetu.common.AuditEntity;
import com.jalsetu.common.Enums.PollutionCategory;
import com.jalsetu.common.Enums.ReportStatus;
import com.jalsetu.common.Enums.Severity;
import com.jalsetu.waterbody.WaterBody;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "pollution_reports")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PollutionReport extends AuditEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "report_code", nullable = false, unique = true, length = 30)
    private String reportCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "water_body_id")
    private WaterBody waterBody;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private PollutionCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Severity severity = Severity.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    @Builder.Default
    private ReportStatus status = ReportStatus.SUBMITTED;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "location_text", nullable = false, length = 255)
    private String locationText;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_officer_id")
    private User assignedOfficer;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "is_illustrative", nullable = false)
    @Builder.Default
    private Boolean isIllustrative = false;

    @Column(name = "resolution_summary", columnDefinition = "TEXT")
    private String resolutionSummary;
    @Column(name = "resolution_requested_at")
    private java.time.Instant resolutionRequestedAt;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolution_requested_by_id")
    private User resolutionRequestedBy;
    @Column(name = "resolution_review_status", length = 30)
    private String resolutionReviewStatus;
    @Column(name = "resolution_review_notes", columnDefinition = "TEXT")
    private String resolutionReviewNotes;
    @Column(name = "resolved_at")
    private java.time.Instant resolvedAt;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by_id")
    private User resolvedBy;
}
