package com.jalsetu.waterbody;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

public class WaterBodyDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WaterBodyResponse {
        private Long id;
        private String code;
        private String name;
        private String type;
        private Double latitude;
        private Double longitude;
        private String boundaryNote;
        private Boolean isIllustrative;
        private Instant createdAt;

        public static WaterBodyResponse from(WaterBody wb) {
            return WaterBodyResponse.builder()
                    .id(wb.getId())
                    .code(wb.getCode())
                    .name(wb.getName())
                    .type(wb.getType().name())
                    .latitude(wb.getLatitude())
                    .longitude(wb.getLongitude())
                    .boundaryNote(wb.getBoundaryNote())
                    .isIllustrative(wb.getIsIllustrative())
                    .createdAt(wb.getCreatedAt())
                    .build();
        }
    }
}
