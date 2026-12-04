package com.jalsetu.hotspot;

import com.jalsetu.common.AuditEntity;
import com.jalsetu.common.Enums.RiskCategory;
import com.jalsetu.waterbody.WaterBody;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "hotspots")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Hotspot extends AuditEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "hotspot_code", nullable = false, unique = true, length = 30)
    private String hotspotCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "water_body_id")
    private WaterBody waterBody;

    @Column(nullable = false, length = 180)
    private String name;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @Column(name = "priority_score", nullable = false)
    private Double priorityScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_category", nullable = false, length = 20)
    private RiskCategory riskCategory;

    @Column(name = "report_count", nullable = false)
    @Builder.Default
    private Integer reportCount = 0;

    @Column(name = "contributing_factors", nullable = false, columnDefinition = "TEXT")
    private String contributingFactors;

    @Column(name = "suggested_action", nullable = false, length = 500)
    private String suggestedAction;

    @Column(name = "last_reported_at")
    private Instant lastReportedAt;

    @Column(name = "is_illustrative", nullable = false)
    @Builder.Default
    private Boolean isIllustrative = true;

    @Column(name = "calculated_at", nullable = false)
    @Builder.Default
    private Instant calculatedAt = Instant.now();
}
