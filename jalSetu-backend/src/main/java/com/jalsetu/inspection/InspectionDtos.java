package com.jalsetu.inspection;

import com.jalsetu.common.Enums.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

public class InspectionDtos {

    @Data
    public static class CreateInspectionRequest {
        private Long reportId;
        private Long waterBodyId;
        @NotNull(message = "Assigned officer is required")
        private Long assignedOfficerId;
        private Priority priority = Priority.MEDIUM;
        private Instant scheduledAt;
        private Instant deadline;
        @Size(max = 5000)
        private String instructions;
        private Double latitude;
        private Double longitude;
    }

    @Data
    public static class UpdateInspectionRequest {
        private InspectionStatus status;
        private Long assignedOfficerId;
        private Priority priority;
        private Instant scheduledAt;
        private Instant deadline;
        @Size(max = 5000)
        private String instructions;
        @Size(max = 5000)
        private String findings;
        @Size(max = 2000)
        private String recommendedAction;
        @Size(max = 5000)
        private String additionalObservations;
        private Severity observedSeverity;
        private Instant inspectionAt;
        private Boolean correctiveActionRequired;
        @Size(max = 5000)
        private String resolutionJustification;
        @Size(max = 2000)
        private String reviewNotes;
        private Double latitude;
        private Double longitude;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class InspectionResponse {
        private Long id;
        private String inspectionCode;
        private Long reportId;
        private String reportCode;
        private Long waterBodyId;
        private String waterBodyName;
        private Long assignedOfficerId;
        private String assignedOfficerName;
        private Long createdById;
        private String createdByName;
        private String priority;
        private String status;
        private Instant deadline;
        private Instant scheduledAt;
        private String instructions;
        private String findings;
        private String recommendedAction;
        private String reviewNotes;
        private String reviewedByName;
        private Double latitude;
        private Double longitude;
        private Instant completedAt;
        private Instant startedAt;
        private Instant findingsSubmittedAt;
        private Instant inspectionAt;
        private String observedSeverity;
        private String additionalObservations;
        private Boolean correctiveActionRequired;
        private String resolutionJustification;
        private String reportCategory;
        private String reportDescription;
        private String reportSeverity;
        private String reportStatus;
        private Instant resolutionRequestedAt;
        private String resolutionReviewStatus;
        private String resolutionReviewNotes;
        private Instant resolvedAt;
        private String reportLocationText;
        private Double reportLatitude;
        private Double reportLongitude;
        private Instant assignmentDate;
        private Instant approvedAt;
        private Instant closedAt;
        private Instant createdAt;
        private Instant updatedAt;

        public static InspectionResponse from(Inspection i) {
            return InspectionResponse.builder()
                    .id(i.getId())
                    .inspectionCode(i.getInspectionCode())
                    .reportId(i.getReport() != null ? i.getReport().getId() : null)
                    .reportCode(i.getReport() != null ? i.getReport().getReportCode() : null)
                    .waterBodyId(i.getWaterBody() != null ? i.getWaterBody().getId() : null)
                    .waterBodyName(i.getWaterBody() != null ? i.getWaterBody().getName() : null)
                    .assignedOfficerId(i.getAssignedOfficer().getId())
                    .assignedOfficerName(i.getAssignedOfficer().getFullName())
                    .createdById(i.getCreatedBy().getId())
                    .createdByName(i.getCreatedBy().getFullName())
                    .priority(i.getPriority().name())
                    .status(i.getStatus().name())
                    .deadline(i.getDeadline())
                    .scheduledAt(i.getScheduledAt())
                    .instructions(i.getInstructions())
                    .findings(i.getFindings())
                    .recommendedAction(i.getRecommendedAction())
                    .reviewNotes(i.getReviewNotes())
                    .reviewedByName(i.getReviewedBy() != null ? i.getReviewedBy().getFullName() : null)
                    .latitude(i.getLatitude())
                    .longitude(i.getLongitude())
                    .completedAt(i.getCompletedAt())
                    .startedAt(i.getStartedAt())
                    .findingsSubmittedAt(i.getFindingsSubmittedAt())
                    .inspectionAt(i.getInspectionAt())
                    .observedSeverity(i.getObservedSeverity() != null ? i.getObservedSeverity().name() : null)
                    .additionalObservations(i.getAdditionalObservations())
                    .correctiveActionRequired(i.getCorrectiveActionRequired())
                    .resolutionJustification(i.getResolutionJustification())
                    .reportCategory(i.getReport() != null ? i.getReport().getCategory().name() : null)
                    .reportDescription(i.getReport() != null ? i.getReport().getDescription() : null)
                    .reportSeverity(i.getReport() != null ? i.getReport().getSeverity().name() : null)
                    .reportStatus(i.getReport() != null ? i.getReport().getStatus().name() : null)
                    .resolutionRequestedAt(i.getReport() != null ? i.getReport().getResolutionRequestedAt() : null)
                    .resolutionReviewStatus(i.getReport() != null ? i.getReport().getResolutionReviewStatus() : null)
                    .resolutionReviewNotes(i.getReport() != null ? i.getReport().getResolutionReviewNotes() : null)
                    .resolvedAt(i.getReport() != null ? i.getReport().getResolvedAt() : null)
                    .reportLocationText(i.getReport() != null ? i.getReport().getLocationText() : null)
                    .reportLatitude(i.getReport() != null ? i.getReport().getLatitude() : null)
                    .reportLongitude(i.getReport() != null ? i.getReport().getLongitude() : null)
                    .assignmentDate(i.getCreatedAt())
                    .approvedAt(i.getApprovedAt())
                    .closedAt(i.getClosedAt())
                    .createdAt(i.getCreatedAt())
                    .updatedAt(i.getUpdatedAt())
                    .build();
        }
    }

    @Data
    public static class CreateActionRequest {
        private Long reportId;
        private Long inspectionId;
        @NotBlank(message = "Title is required")
        @Size(max = 200)
        private String title;
        @NotBlank(message = "Description is required")
        private String description;
        @NotBlank(message = "Responsible team is required")
        @Size(max = 150)
        private String responsibleTeam;
        private Priority priority = Priority.MEDIUM;
        private Instant dueDate;
        private Long assignedOfficerId;
    }

    @Data
    public static class UpdateActionRequest {
        private ActionStatus status;
        private Long assignedOfficerId;
        private Instant dueDate;
        private Instant extensionRequestedDueDate;
        @Size(max = 2000)
        private String extensionRequestNotes;
        @Size(max = 5000)
        private String completionNotes;
        @Size(max = 2000)
        private String reviewNotes;
        private Boolean workLocationConfirmed;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class ActionResponse {
        private Long id;
        private String actionCode;
        private Long reportId;
        private String reportCode;
        private Long inspectionId;
        private String inspectionCode;
        private String createdByName;
        private String approvedByName;
        private Long assignedOfficerId;
        private String assignedOfficerName;
        private String title;
        private String description;
        private String responsibleTeam;
        private String priority;
        private String status;
        private Instant dueDate;
        private String completionNotes;
        private Instant completedAt;
        private Instant approvedAt;
        private Instant extensionRequestedDueDate;
        private String extensionRequestNotes;
        private String reviewNotes;
        private Boolean workLocationConfirmed;
        private Instant createdAt;
        private Instant updatedAt;

        public static ActionResponse from(CorrectiveAction a) {
            return ActionResponse.builder()
                    .id(a.getId())
                    .actionCode(a.getActionCode())
                    .reportId(a.getReport() != null ? a.getReport().getId() : null)
                    .reportCode(a.getReport() != null ? a.getReport().getReportCode() : null)
                    .inspectionId(a.getInspection() != null ? a.getInspection().getId() : null)
                    .inspectionCode(a.getInspection() != null ? a.getInspection().getInspectionCode() : null)
                    .createdByName(a.getCreatedBy().getFullName())
                    .approvedByName(a.getApprovedBy() != null ? a.getApprovedBy().getFullName() : null)
                    .assignedOfficerId(a.getAssignedOfficer() != null ? a.getAssignedOfficer().getId() : null)
                    .assignedOfficerName(a.getAssignedOfficer() != null ? a.getAssignedOfficer().getFullName() : null)
                    .title(a.getTitle())
                    .description(a.getDescription())
                    .responsibleTeam(a.getResponsibleTeam())
                    .priority(a.getPriority().name())
                    .status(a.getStatus().name())
                    .dueDate(a.getDueDate())
                    .completionNotes(a.getCompletionNotes())
                    .completedAt(a.getCompletedAt())
                    .approvedAt(a.getApprovedAt())
                    .extensionRequestedDueDate(a.getExtensionRequestedDueDate())
                    .extensionRequestNotes(a.getExtensionRequestNotes())
                    .reviewNotes(a.getReviewNotes())
                    .workLocationConfirmed(a.getWorkLocationConfirmed())
                    .createdAt(a.getCreatedAt())
                    .updatedAt(a.getUpdatedAt())
                    .build();
        }
    }
}
