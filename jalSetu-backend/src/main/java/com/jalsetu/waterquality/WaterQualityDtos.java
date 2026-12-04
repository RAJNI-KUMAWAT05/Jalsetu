package com.jalsetu.waterquality;

import com.jalsetu.common.Enums.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

public class WaterQualityDtos {

    @Data
    public static class CreateReadingRequest {
        @NotNull private Long waterBodyId;
        @NotNull private Long dataSourceId;
        @NotBlank @Size(max = 200) private String samplingLocation;
        @NotNull private Double latitude;
        @NotNull private Double longitude;
        @NotNull private Instant sampledAt;
        private Boolean isSimulated = true;
        private Boolean isVerified = false;
        private WaterQualityProvenance provenance;
        @Size(max = 500) private String notes;
        @Valid private List<MeasurementInput> measurements;
    }

    @Data
    public static class MeasurementInput {
        @NotNull private WaterQualityParameter parameter;
        @NotNull private Double value;
        @NotBlank private String unit;
        private ParameterStatus status = ParameterStatus.WITHIN_RANGE;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class ReadingResponse {
        private Long id;
        private String sampleCode;
        private Long waterBodyId;
        private String waterBodyName;
        private String dataSourceName;
        private String dataSourceType;
        private Boolean dataSourceVerified;
        private String provenance;
        private Long verifiedById;
        private String verifiedByName;
        private Instant verifiedAt;
        private String samplingLocation;
        private Double latitude;
        private Double longitude;
        private Instant sampledAt;
        private Boolean isSimulated;
        private Boolean isVerified;
        private String notes;
        private List<MeasurementResponse> measurements;
        private Instant createdAt;

        public static ReadingResponse from(WaterQualityReading r) {
            ReadingResponseBuilder b = ReadingResponse.builder()
                    .id(r.getId())
                    .sampleCode(r.getSampleCode())
                    .waterBodyId(r.getWaterBody() != null ? r.getWaterBody().getId() : null)
                    .waterBodyName(r.getWaterBody() != null ? r.getWaterBody().getName() : null)
                    .dataSourceName(r.getDataSource() != null ? r.getDataSource().getName() : null)
                    .dataSourceType(r.getDataSource() != null ? r.getDataSource().getSourceType().name() : null)
                    .dataSourceVerified(r.getDataSource() != null ? r.getDataSource().getIsVerified() : null)
                    .provenance(r.getProvenance() != null ? r.getProvenance().name() : null)
                    .verifiedById(r.getVerifiedBy() != null ? r.getVerifiedBy().getId() : null)
                    .verifiedByName(r.getVerifiedBy() != null ? r.getVerifiedBy().getFullName() : null)
                    .verifiedAt(r.getVerifiedAt())
                    .samplingLocation(r.getSamplingLocation())
                    .latitude(r.getLatitude())
                    .longitude(r.getLongitude())
                    .sampledAt(r.getSampledAt())
                    .isSimulated(r.getIsSimulated())
                    .isVerified(r.getIsVerified())
                    .notes(r.getNotes())
                    .createdAt(r.getCreatedAt());

            if (r.getMeasurements() != null) {
                b.measurements(r.getMeasurements().stream().map(MeasurementResponse::from).toList());
            }
            return b.build();
        }
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class MeasurementResponse {
        private Long id;
        private String parameter;
        private Double value;
        private String unit;
        private String status;

        public static MeasurementResponse from(WaterQualityMeasurement m) {
            return MeasurementResponse.builder()
                    .id(m.getId())
                    .parameter(m.getParameter().name())
                    .value(m.getValue())
                    .unit(m.getUnit())
                    .status(m.getStatus().name())
                    .build();
        }
    }
}
