package com.jalsetu.hotspot;

import com.jalsetu.common.Enums.RiskCategory;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

public class HotspotDtos {

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class HotspotResponse {
        private Long id;
        private String hotspotCode;
        private Long waterBodyId;
        private String waterBodyName;
        private String name;
        private Double latitude;
        private Double longitude;
        private Double priorityScore;
        private String riskCategory;
        private Integer reportCount;
        private String contributingFactors;
        private String suggestedAction;
        private Instant lastReportedAt;
        private Boolean isIllustrative;
        private Instant calculatedAt;

        public static HotspotResponse from(Hotspot h) {
            return HotspotResponse.builder()
                    .id(h.getId())
                    .hotspotCode(h.getHotspotCode())
                    .waterBodyId(h.getWaterBody() != null ? h.getWaterBody().getId() : null)
                    .waterBodyName(h.getWaterBody() != null ? h.getWaterBody().getName() : null)
                    .name(h.getName())
                    .latitude(h.getLatitude())
                    .longitude(h.getLongitude())
                    .priorityScore(h.getPriorityScore())
                    .riskCategory(h.getRiskCategory().name())
                    .reportCount(h.getReportCount())
                    .contributingFactors(h.getContributingFactors())
                    .suggestedAction(h.getSuggestedAction())
                    .lastReportedAt(h.getLastReportedAt())
                    .isIllustrative(h.getIsIllustrative())
                    .calculatedAt(h.getCalculatedAt())
                    .build();
        }
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class HotspotStats {
        private long totalHotspots;
        private long highPriority;
        private long mediumPriority;
        private long lowPriority;
    }
}
