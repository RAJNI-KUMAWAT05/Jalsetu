package com.jalsetu.waterquality;

import com.jalsetu.auth.SecurityUtils;
import com.jalsetu.auth.User;
import com.jalsetu.common.PageResponse;
import com.jalsetu.common.ResourceNotFoundException;
import com.jalsetu.waterbody.WaterBody;
import com.jalsetu.waterbody.WaterBodyRepository;
import com.jalsetu.hotspot.HotspotScoringService;
import com.jalsetu.notification.NotificationService;
import com.jalsetu.common.Enums.NotificationType;
import com.jalsetu.common.Enums.ParameterStatus;
import com.jalsetu.waterquality.WaterQualityDtos.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class WaterQualityService {

    private final WaterQualityReadingRepository readingRepository;
    private final DataSourceRepository dataSourceRepository;
    private final WaterBodyRepository waterBodyRepository;
    private final SecurityUtils securityUtils;
    private final HotspotScoringService hotspotScoringService;
    private final NotificationService notificationService;

    @Transactional
    public ReadingResponse createReading(CreateReadingRequest request) {
        User user = securityUtils.getCurrentUser();
        WaterBody wb = waterBodyRepository.findById(request.getWaterBodyId())
                .orElseThrow(() -> new ResourceNotFoundException("Water body not found"));
        DataSource ds = dataSourceRepository.findById(request.getDataSourceId())
                .orElseThrow(() -> new ResourceNotFoundException("Data source not found"));

        String sampleCode = "WQ-" + String.format("%04d", ThreadLocalRandom.current().nextInt(1, 9999));

        WaterQualityReading reading = WaterQualityReading.builder()
                .sampleCode(sampleCode)
                .waterBody(wb)
                .dataSource(ds)
                .recordedBy(user)
                .samplingLocation(request.getSamplingLocation())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .sampledAt(request.getSampledAt())
                .isSimulated(Boolean.TRUE.equals(request.getIsSimulated())
                        || request.getProvenance() == WaterQualityProvenance.SIMULATED
                        || ds.getSourceType() == com.jalsetu.common.Enums.DataSourceType.SIMULATED)
                .isVerified(false)
                .provenance(resolveProvenance(request.getIsSimulated(), request.getProvenance(), ds))
                .notes(request.getNotes())
                .build();

        if (request.getMeasurements() != null) {
            for (MeasurementInput mi : request.getMeasurements()) {
                WaterQualityMeasurement m = WaterQualityMeasurement.builder()
                        .reading(reading)
                        .parameter(mi.getParameter())
                        .value(mi.getValue())
                        .unit(mi.getUnit())
                        .status(mi.getStatus() != null ? mi.getStatus() : com.jalsetu.common.Enums.ParameterStatus.WITHIN_RANGE)
                        .build();
                reading.getMeasurements().add(m);
            }
        }

        reading = readingRepository.save(reading);
        if (Boolean.TRUE.equals(reading.getIsVerified())) hotspotScoringService.recalculateWaterBody(wb.getId());
        return ReadingResponse.from(reading);
    }

    @Transactional(readOnly = true)
    public ReadingResponse getReading(Long id) {
        WaterQualityReading reading = readingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Reading not found"));
        return ReadingResponse.from(reading);
    }

    @Transactional(readOnly = true)
    public ReadingResponse getLatestReading() {
        WaterQualityReading reading = readingRepository.findTopByOrderBySampledAtDesc()
                .orElseThrow(() -> new ResourceNotFoundException("No readings found"));
        return ReadingResponse.from(reading);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReadingResponse> listReadings(
            Long waterBodyId, Boolean isSimulated, Instant fromDate, Instant toDate, Pageable pageable) {
        Page<ReadingResponse> page = readingRepository.searchReadings(waterBodyId, isSimulated, fromDate, toDate, pageable)
                .map(ReadingResponse::from);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public List<ReadingResponse> getTrends(Long waterBodyId, com.jalsetu.common.Enums.WaterQualityParameter parameter) {
        return readingRepository.findByWaterBodyIdOrderBySampledAtAsc(waterBodyId)
                .stream()
                .map(r -> {
                    ReadingResponse resp = ReadingResponse.from(r);
                    if (parameter != null && resp.getMeasurements() != null) {
                        resp.setMeasurements(resp.getMeasurements().stream()
                                .filter(m -> m.getParameter().equals(parameter.name()))
                                .toList());
                    }
                    return resp;
                })
                .toList();
    }

    @Transactional
    public ReadingResponse verifyReading(Long id) {
        WaterQualityReading reading = readingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Reading not found"));
        reading.setIsVerified(true);
        reading.setVerifiedBy(securityUtils.getCurrentUser());
        reading.setVerifiedAt(Instant.now());
        reading = readingRepository.save(reading);
        boolean abnormal = reading.getMeasurements().stream().anyMatch(m -> m.getStatus() == ParameterStatus.MONITOR
                || m.getStatus() == ParameterStatus.CRITICAL);
        if (abnormal && !Boolean.TRUE.equals(reading.getIsSimulated())) {
            notificationService.notifyAdmins("Abnormal verified water-quality reading",
                    reading.getSampleCode() + " has a verified out-of-range parameter.",
                    NotificationType.WATER_QUALITY_ALERT, "WATER_QUALITY", reading.getId());
        }
        hotspotScoringService.recalculateWaterBody(reading.getWaterBody().getId());
        return ReadingResponse.from(reading);
    }

    private WaterQualityProvenance resolveProvenance(Boolean requestedSimulated,
                                                       WaterQualityProvenance requested, DataSource source) {
        if (Boolean.TRUE.equals(requestedSimulated) || requested == WaterQualityProvenance.SIMULATED
                || source.getSourceType() == com.jalsetu.common.Enums.DataSourceType.SIMULATED) {
            return WaterQualityProvenance.SIMULATED;
        }
        if (requested == WaterQualityProvenance.CITIZEN_REPORTED) return WaterQualityProvenance.CITIZEN_REPORTED;
        if (source.getSourceType() == com.jalsetu.common.Enums.DataSourceType.AUTHORITY_VERIFIED
                && Boolean.TRUE.equals(source.getIsVerified())) return WaterQualityProvenance.OFFICIALLY_SOURCED;
        return WaterQualityProvenance.FIELD_VERIFIED;
    }

    @Transactional
    public void deleteReading(Long id) {
        if (!readingRepository.existsById(id)) {
            throw new ResourceNotFoundException("Reading not found");
        }
        readingRepository.deleteById(id);
    }

    public List<DataSourceDtos.DataSourceResponse> listDataSources() {
        return dataSourceRepository.findAll().stream()
                .map(DataSourceDtos.DataSourceResponse::from)
                .toList();
    }
}
