package com.jalsetu.inspection;

import com.jalsetu.common.ApiResponse;
import com.jalsetu.common.Enums.ActionStatus;
import com.jalsetu.common.PageResponse;
import com.jalsetu.inspection.InspectionDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import com.jalsetu.report.ReportDtos.ImageResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/actions")
@RequiredArgsConstructor
public class CorrectiveActionController {

    private final InspectionService inspectionService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ActionResponse>> create(
            @Valid @RequestBody CreateActionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Corrective action created", inspectionService.createAction(request)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<PageResponse<ActionResponse>>> list(
            @RequestParam(required = false) ActionStatus status,
            @RequestParam(required = false) Long reportId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return ResponseEntity.ok(ApiResponse.ok(inspectionService.listActions(status, reportId, pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<ActionResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(inspectionService.getAction(id)));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<ActionResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateActionRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Corrective action updated", inspectionService.updateAction(id, request)));
    }

    @PostMapping(value = "/{id}/evidence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<List<ImageResponse>>> uploadEvidence(
            @PathVariable Long id, @RequestPart("images") List<MultipartFile> images) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Action evidence uploaded", inspectionService.uploadActionEvidence(id, images)));
    }

    @GetMapping("/{id}/evidence")
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<List<ImageResponse>>> getEvidence(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(inspectionService.getActionEvidence(id)));
    }
}
