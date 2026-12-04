package com.jalsetu;

import com.jalsetu.auth.SecurityUtils;
import com.jalsetu.auth.User;
import com.jalsetu.common.Enums.DataSourceType;
import com.jalsetu.hotspot.HotspotScoringService;
import com.jalsetu.notification.NotificationService;
import com.jalsetu.waterbody.WaterBody;
import com.jalsetu.waterbody.WaterBodyRepository;
import com.jalsetu.waterquality.*;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class WaterQualityProvenanceTest {
    @Test
    void reviewingSimulatedReadingRecordsReviewerButKeepsItSimulated() {
        WaterQualityReadingRepository readings = mock(WaterQualityReadingRepository.class);
        DataSourceRepository sources = mock(DataSourceRepository.class);
        WaterBodyRepository waterBodies = mock(WaterBodyRepository.class);
        SecurityUtils security = mock(SecurityUtils.class);
        HotspotScoringService hotspots = mock(HotspotScoringService.class);
        NotificationService notifications = mock(NotificationService.class);
        WaterBody waterBody = WaterBody.builder().id(4L).name("Test Lake").build();
        DataSource source = DataSource.builder().id(3L).name("Demo source").sourceType(DataSourceType.SIMULATED)
                .isVerified(false).build();
        User reviewer = User.builder().id(9L).fullName("Administrator").build();
        WaterQualityReading reading = WaterQualityReading.builder().id(12L).sampleCode("WQ-0012")
                .waterBody(waterBody).dataSource(source).sampledAt(Instant.now())
                .isSimulated(true).isVerified(false).provenance(WaterQualityProvenance.SIMULATED).build();
        when(readings.findById(12L)).thenReturn(Optional.of(reading));
        when(readings.save(reading)).thenReturn(reading);
        when(security.getCurrentUser()).thenReturn(reviewer);

        WaterQualityService service = new WaterQualityService(readings, sources, waterBodies, security,
                hotspots, notifications);
        WaterQualityDtos.ReadingResponse response = service.verifyReading(12L);

        assertThat(reading.getIsVerified()).isTrue();
        assertThat(reading.getIsSimulated()).isTrue();
        assertThat(reading.getProvenance()).isEqualTo(WaterQualityProvenance.SIMULATED);
        assertThat(reading.getVerifiedBy()).isSameAs(reviewer);
        assertThat(reading.getVerifiedAt()).isNotNull();
        assertThat(response.getDataSourceType()).isEqualTo("SIMULATED");
        assertThat(response.getProvenance()).isEqualTo("SIMULATED");
    }
}
