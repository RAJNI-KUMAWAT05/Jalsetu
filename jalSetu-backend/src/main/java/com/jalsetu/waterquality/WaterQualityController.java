package com.jalsetu.waterquality;

import com.jalsetu.common.ApiResponse;
import com.jalsetu.common.PageResponse;
import com.jalsetu.waterquality.WaterQualityDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/water-quality")
@RequiredArgsConstructor
public class WaterQualityController {

    private final WaterQualityService waterQualityService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<ReadingResponse>> createReading(
            @Valid @RequestBody CreateReadingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Reading recorded", waterQualityService.createReading(request)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<ReadingResponse>>> list(
            @RequestParam(required = false) Long waterBodyId,
            @RequestParam(required = false) Boolean isSimulated,
            @RequestParam(required = false) Instant fromDate,
            @RequestParam(required = false) Instant toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "sampledAt"));
        return ResponseEntity.ok(ApiResponse.ok(
                waterQualityService.listReadings(waterBodyId, isSimulated, fromDate, toDate, pageable)));
    }

    @GetMapping("/latest")
    public ResponseEntity<ApiResponse<ReadingResponse>> latest() {
        return ResponseEntity.ok(ApiResponse.ok(waterQualityService.getLatestReading()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ReadingResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(waterQualityService.getReading(id)));
    }

    @GetMapping("/trends/{waterBodyId}")
    public ResponseEntity<ApiResponse<List<ReadingResponse>>> trends(
            @PathVariable Long waterBodyId,
            @RequestParam(required = false) com.jalsetu.common.Enums.WaterQualityParameter parameter) {
        return ResponseEntity.ok(ApiResponse.ok(waterQualityService.getTrends(waterBodyId, parameter)));
    }

    @PatchMapping("/{id}/verify")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ReadingResponse>> verify(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Reading verified", waterQualityService.verifyReading(id)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        waterQualityService.deleteReading(id);
        return ResponseEntity.ok(ApiResponse.ok("Reading deleted", null));
    }

    @GetMapping("/data-sources")
    public ResponseEntity<ApiResponse<List<DataSourceDtos.DataSourceResponse>>> dataSources() {
        return ResponseEntity.ok(ApiResponse.ok(waterQualityService.listDataSources()));
    }
}
