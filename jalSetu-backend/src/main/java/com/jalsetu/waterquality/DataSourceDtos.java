package com.jalsetu.waterquality;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

public class DataSourceDtos {

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class DataSourceResponse {
        private Long id;
        private String code;
        private String name;
        private String sourceType;
        private String organization;
        private String description;
        private Boolean isVerified;
        private Instant createdAt;

        public static DataSourceResponse from(DataSource ds) {
            return DataSourceResponse.builder()
                    .id(ds.getId())
                    .code(ds.getCode())
                    .name(ds.getName())
                    .sourceType(ds.getSourceType().name())
                    .organization(ds.getOrganization())
                    .description(ds.getDescription())
                    .isVerified(ds.getIsVerified())
                    .createdAt(ds.getCreatedAt())
                    .build();
        }
    }
}
