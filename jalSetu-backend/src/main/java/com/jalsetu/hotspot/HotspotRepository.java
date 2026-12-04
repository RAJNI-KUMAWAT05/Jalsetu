package com.jalsetu.hotspot;

import com.jalsetu.common.Enums.RiskCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HotspotRepository extends JpaRepository<Hotspot, Long> {
    Optional<Hotspot> findByHotspotCode(String hotspotCode);
    List<Hotspot> findAllByOrderByPriorityScoreDesc();
    long countByRiskCategory(RiskCategory riskCategory);
    long countByRiskCategoryAndIsIllustrativeFalse(RiskCategory riskCategory);
    long countByIsIllustrativeFalse();
}
