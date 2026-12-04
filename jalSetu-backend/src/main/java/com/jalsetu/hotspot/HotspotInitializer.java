package com.jalsetu.hotspot;

import com.jalsetu.waterbody.WaterBodyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class HotspotInitializer implements ApplicationRunner {

    private final HotspotRepository hotspotRepository;
    private final WaterBodyRepository waterBodyRepository;
    private final HotspotScoringService hotspotScoringService;

    @Override
    public void run(ApplicationArguments args) {
        if (hotspotRepository.count() == 0 && waterBodyRepository.count() > 0) {
            log.info("No hotspots present at startup; computing initial hotspot scores...");
            hotspotScoringService.recalculateHotspots();
        }
    }
}
