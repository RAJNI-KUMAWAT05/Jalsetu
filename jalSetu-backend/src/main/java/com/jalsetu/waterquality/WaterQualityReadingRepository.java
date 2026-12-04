package com.jalsetu.waterquality;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface WaterQualityReadingRepository extends JpaRepository<WaterQualityReading, Long> {
    Optional<WaterQualityReading> findBySampleCode(String sampleCode);

    @Query("""
            SELECT w FROM WaterQualityReading w
            LEFT JOIN FETCH w.waterBody
            LEFT JOIN FETCH w.dataSource
            LEFT JOIN FETCH w.verifiedBy
            WHERE (:waterBodyId IS NULL OR w.waterBody.id = :waterBodyId)
              AND (:isSimulated IS NULL OR w.isSimulated = :isSimulated)
              AND (:fromDate IS NULL OR w.sampledAt >= :fromDate)
              AND (:toDate IS NULL OR w.sampledAt <= :toDate)
            """)
    Page<WaterQualityReading> searchReadings(
            @Param("waterBodyId") Long waterBodyId,
            @Param("isSimulated") Boolean isSimulated,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate,
            Pageable pageable);

    Optional<WaterQualityReading> findTopByOrderBySampledAtDesc();
    List<WaterQualityReading> findByWaterBodyIdOrderBySampledAtAsc(Long waterBodyId);
}
