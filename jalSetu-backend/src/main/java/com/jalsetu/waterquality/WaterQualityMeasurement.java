package com.jalsetu.waterquality;

import com.jalsetu.common.Enums.ParameterStatus;
import com.jalsetu.common.Enums.WaterQualityParameter;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "water_quality_measurements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WaterQualityMeasurement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reading_id", nullable = false)
    private WaterQualityReading reading;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private WaterQualityParameter parameter;

    @Column(name = "measurement_value", nullable = false)
    private Double value;

    @Column(nullable = false, length = 30)
    private String unit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private ParameterStatus status = ParameterStatus.WITHIN_RANGE;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
