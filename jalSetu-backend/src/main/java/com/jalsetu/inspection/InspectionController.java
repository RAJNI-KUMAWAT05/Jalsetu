package com.jalsetu.inspection;

import com.jalsetu.common.ApiResponse;
import com.jalsetu.common.Enums.*;
import com.jalsetu.common.PageResponse;
import com.jalsetu.inspection.InspectionDtos.*;
import com.jalsetu.report.ReportDtos.ImageResponse;
import com.jalsetu.report.ReportDtos.StatusHistoryResponse;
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

@RestController
@RequestMapping("/api/inspections")
@RequiredArgsConstructor
public class InspectionController {

    private final InspectionService inspectionService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<InspectionResponse>> create(
            @Valid @RequestBody CreateInspectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Inspection created", inspectionService.createInspection(request)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<PageResponse<InspectionResponse>>> list(
            @RequestParam(required = false) InspectionStatus status,
            @RequestParam(required = false) Long reportId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (page < 0 || size < 1) throw new com.jalsetu.common.BadRequestException("Page must be non-negative and size positive");
        PageRequest pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        return ResponseEntity.ok(ApiResponse.ok(inspectionService.listInspections(status, reportId, pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<InspectionResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(inspectionService.getInspection(id)));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<List<StatusHistoryResponse>>> getHistory(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(inspectionService.getInspectionHistory(id)));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<InspectionResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateInspectionRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Inspection updated", inspectionService.updateInspection(id, request)));
    }

    @PostMapping(value = "/{id}/evidence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<List<ImageResponse>>> uploadEvidence(
            @PathVariable Long id,
            @RequestPart("images") List<MultipartFile> images) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Evidence uploaded", inspectionService.uploadEvidence(id, images)));
    }

    @GetMapping("/{id}/evidence")
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<List<ImageResponse>>> getEvidence(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(inspectionService.getEvidence(id)));
    }
}
