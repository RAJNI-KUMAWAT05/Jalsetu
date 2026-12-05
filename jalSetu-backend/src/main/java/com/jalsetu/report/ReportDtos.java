package com.jalsetu.report;

import com.jalsetu.common.Enums.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

public class ReportDtos {

    @Data
    public static class CreateReportRequest {
        @NotNull(message = "Pollution category is required")
        private PollutionCategory category;

        private Severity severity = Severity.MEDIUM;

        @NotBlank(message = "Description is required")
        @Size(min = 10, max = 2000)
        private String description;

        @NotBlank(message = "Location text is required")
        @Size(max = 255)
        private String locationText;

        @NotNull(message = "Latitude is required")
        @DecimalMin(value = "-90.0") @DecimalMax(value = "90.0")
        private Double latitude;

        @NotNull(message = "Longitude is required")
        @DecimalMin(value = "-180.0") @DecimalMax(value = "180.0")
        private Double longitude;

        private Long waterBodyId;
    }

    @Data
    public static class UpdateReportStatusRequest {
        @NotNull(message = "New status is required")
        private ReportStatus status;

        private String rejectionReason;
        private Long assignedOfficerId;
        private String remarks;
    }

    @Data
    public static class ResolutionRequest {
        @NotBlank(message = "Resolution summary is required")
        @Size(min = 10, max = 3000)
        private String resolutionSummary;
    }

    @Data
    public static class ResolutionReviewRequest {
        @NotBlank(message = "Review notes are required")
        @Size(min = 5, max = 2000)
        private String reviewNotes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReportResponse {
        private Long id;
        private String reportCode;
        private String reporterName;
        private Long reporterId;
        private String category;
        private String severity;
        private String status;
        private String description;
        private String locationText;
        private Double latitude;
        private Double longitude;
        private Long waterBodyId;
        private String waterBodyName;
        private Long assignedOfficerId;
        private String assignedOfficerName;
        private String rejectionReason;
        private Boolean isIllustrative;
        private List<ImageResponse> images;
        private Instant createdAt;
        private Instant updatedAt;
        private String resolutionSummary;
        private Instant resolutionRequestedAt;
        private String resolutionRequestedByName;
        private String resolutionReviewStatus;
        private String resolutionReviewNotes;
        private Instant resolvedAt;
        private String resolvedByName;

        public static ReportResponse from(PollutionReport r) {
            return from(r, null);
        }

        public static ReportResponse from(PollutionReport r, List<ReportImage> imgs) {
            ReportResponseBuilder builder = ReportResponse.builder()
                    .id(r.getId())
                    .reportCode(r.getReportCode())
                    .reporterName(r.getReporter() != null ? r.getReporter().getFullName() : null)
                    .reporterId(r.getReporter() != null ? r.getReporter().getId() : null)
                    .category(r.getCategory().name())
                    .severity(r.getSeverity().name())
                    .status(r.getStatus().name())
                    .description(r.getDescription())
                    .locationText(r.getLocationText())
                    .latitude(r.getLatitude())
                    .longitude(r.getLongitude())
                    .waterBodyId(r.getWaterBody() != null ? r.getWaterBody().getId() : null)
                    .waterBodyName(r.getWaterBody() != null ? r.getWaterBody().getName() : null)
                    .assignedOfficerId(r.getAssignedOfficer() != null ? r.getAssignedOfficer().getId() : null)
                    .assignedOfficerName(r.getAssignedOfficer() != null ? r.getAssignedOfficer().getFullName() : null)
                    .rejectionReason(r.getRejectionReason())
                    .isIllustrative(r.getIsIllustrative())
                    .createdAt(r.getCreatedAt())
                    .updatedAt(r.getUpdatedAt());
            builder.resolutionSummary(r.getResolutionSummary())
                    .resolutionRequestedAt(r.getResolutionRequestedAt())
                    .resolutionRequestedByName(r.getResolutionRequestedBy() != null ? r.getResolutionRequestedBy().getFullName() : null)
                    .resolutionReviewStatus(r.getResolutionReviewStatus())
                    .resolutionReviewNotes(r.getResolutionReviewNotes())
                    .resolvedAt(r.getResolvedAt())
                    .resolvedByName(r.getResolvedBy() != null ? r.getResolvedBy().getFullName() : null);

            if (imgs != null) {
                builder.images(imgs.stream().map(ImageResponse::from).toList());
            }
            return builder.build();
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ImageResponse {
        private Long id;
        private String fileName;
        private String originalFileName;
        private String contentType;
        private Long fileSize;
        private String url;
        private Instant createdAt;
        private String evidenceType;

        public static ImageResponse from(ReportImage img) {
            return ImageResponse.builder()
                    .id(img.getId())
                    .fileName(img.getFileName())
                    .originalFileName(img.getOriginalFileName())
                    .contentType(img.getContentType())
                    .fileSize(img.getFileSize())
                    .url("/api/files/" + img.getFileName())
                    .evidenceType(img.getEvidenceType() == null ? "REPORT" : img.getEvidenceType().name())
                    .createdAt(img.getCreatedAt())
                    .build();
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StatusHistoryResponse {
        private Long id;
        private String entityType;
        private Long entityId;
        private String fromStatus;
        private String toStatus;
        private String changedByName;
        private String remarks;
        private Instant createdAt;

        public static StatusHistoryResponse from(StatusHistory sh) {
            return StatusHistoryResponse.builder()
                    .id(sh.getId())
                    .entityType(sh.getEntityType().name())
                    .entityId(sh.getEntityId())
                    .fromStatus(sh.getFromStatus())
                    .toStatus(sh.getToStatus())
                    .changedByName(sh.getChangedBy() != null ? sh.getChangedBy().getFullName() : null)
                    .remarks(sh.getRemarks())
                    .createdAt(sh.getCreatedAt())
                    .build();
        }
    }
}
