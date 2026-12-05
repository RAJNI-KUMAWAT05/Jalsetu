package com.jalsetu.report;

import com.jalsetu.common.ApiResponse;
import com.jalsetu.common.BadRequestException;
import com.jalsetu.common.Enums.*;
import com.jalsetu.common.PageResponse;
import com.jalsetu.report.ReportDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Set;
import java.time.Instant;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "createdAt", "updatedAt", "reportCode", "status", "severity", "category"
    );

    private final ReportService reportService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CITIZEN')")
    public ResponseEntity<ApiResponse<ReportResponse>> createReport(
            @Valid @RequestPart("report") CreateReportRequest request,
            @RequestPart(value = "images", required = false) List<MultipartFile> images) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Report submitted successfully", reportService.createReport(request, images)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<ReportResponse>>> listReports(
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(required = false) PollutionCategory category,
            @RequestParam(required = false) Severity severity,
            @RequestParam(required = false) Long waterBodyId,
            @RequestParam(required = false) Instant fromDate,
            @RequestParam(required = false) Instant toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir) {
        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException("Invalid sort field: " + sortBy);
        }
        Sort sort = Sort.by(Sort.Direction.fromString(sortDir), sortBy);
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequestException("Page must be non-negative and size must be between 1 and 100");
        }
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BadRequestException("fromDate must be before or equal to toDate");
        }
        PageRequest pageable = PageRequest.of(page, size, sort);
        return ResponseEntity.ok(ApiResponse.ok(
                reportService.listReports(status, category, severity, waterBodyId, fromDate, toDate, search, pageable)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ReportResponse>> getReport(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(reportService.getReportById(id)));
    }

    @GetMapping("/code/{reportCode}")
    public ResponseEntity<ApiResponse<ReportResponse>> getReportByCode(@PathVariable String reportCode) {
        return ResponseEntity.ok(ApiResponse.ok(reportService.getReportByCode(reportCode)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<ReportResponse>> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateReportStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Report status updated", reportService.updateReportStatus(id, request)));
    }

    @PostMapping("/{id}/resolution-request")
    @PreAuthorize("hasRole('FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<ReportResponse>> requestResolution(
            @PathVariable Long id, @Valid @RequestBody ResolutionRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Resolution submitted for Admin approval",
                reportService.requestResolution(id, request)));
    }

    @PostMapping(value = "/{id}/resolution-evidence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<List<ImageResponse>>> uploadResolutionEvidence(
            @PathVariable Long id, @RequestPart("images") List<MultipartFile> images) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Resolution evidence uploaded", reportService.uploadResolutionEvidence(id, images)));
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ReportResponse>> approveResolution(
            @PathVariable Long id, @Valid @RequestBody ResolutionRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Issue resolution approved", reportService.approveResolution(id, request)));
    }

    @PostMapping("/{id}/resolution-reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ReportResponse>> rejectResolution(
            @PathVariable Long id, @Valid @RequestBody ResolutionReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Resolution returned for field follow-up",
                reportService.rejectResolution(id, request)));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<ApiResponse<List<StatusHistoryResponse>>> getHistory(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(reportService.getReportHistory(id)));
    }
}
