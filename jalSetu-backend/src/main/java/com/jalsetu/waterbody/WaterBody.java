package com.jalsetu.waterbody;

import com.jalsetu.common.AuditEntity;
import com.jalsetu.common.Enums.WaterBodyType;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "water_bodies")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WaterBody extends AuditEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private WaterBodyType type;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @Column(name = "boundary_note", length = 255)
    private String boundaryNote;

    @Column(name = "is_illustrative", nullable = false)
    @Builder.Default
    private Boolean isIllustrative = true;
}
