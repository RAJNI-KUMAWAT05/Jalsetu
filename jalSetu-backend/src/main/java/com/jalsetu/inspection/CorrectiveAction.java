package com.jalsetu.inspection;

import com.jalsetu.auth.User;
import com.jalsetu.common.AuditEntity;
import com.jalsetu.common.Enums.ActionStatus;
import com.jalsetu.common.Enums.Priority;
import com.jalsetu.report.PollutionReport;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "corrective_actions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CorrectiveAction extends AuditEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "action_code", nullable = false, unique = true, length = 30)
    private String actionCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id")
    private PollutionReport report;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inspection_id")
    private Inspection inspection;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", nullable = false)
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_id")
    private User approvedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_officer_id")
    private User assignedOfficer;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "responsible_team", nullable = false, length = 150)
    private String responsibleTeam;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Priority priority = Priority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private ActionStatus status = ActionStatus.PENDING;

    @Column(name = "due_date")
    private Instant dueDate;

    @Column(name = "completion_notes", columnDefinition = "TEXT")
    private String completionNotes;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "extension_requested_due_date")
    private Instant extensionRequestedDueDate;

    @Column(name = "extension_request_notes", columnDefinition = "TEXT")
    private String extensionRequestNotes;

    @Column(name = "review_notes", columnDefinition = "TEXT")
    private String reviewNotes;

    @Column(name = "work_location_confirmed", nullable = false)
    @Builder.Default
    private Boolean workLocationConfirmed = false;
}
