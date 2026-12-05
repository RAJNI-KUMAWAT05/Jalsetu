package com.jalsetu.report;

import com.jalsetu.auth.SecurityUtils;
import com.jalsetu.common.Enums.RoleName;
import com.jalsetu.common.ForbiddenException;
import com.jalsetu.common.ResourceNotFoundException;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileStorageService fileStorageService;
    private final ReportImageRepository imageRepository;
    private final SecurityUtils securityUtils;
    private final com.jalsetu.cleanup.CleanupEvidenceRepository cleanupEvidenceRepository;
    private final com.jalsetu.inspection.InspectionRepository inspectionRepository;

    public FileController(FileStorageService fileStorageService, ReportImageRepository imageRepository,
                          SecurityUtils securityUtils, com.jalsetu.cleanup.CleanupEvidenceRepository cleanupEvidenceRepository,
                          com.jalsetu.inspection.InspectionRepository inspectionRepository) {
        this.fileStorageService = fileStorageService;
        this.imageRepository = imageRepository;
        this.securityUtils = securityUtils;
        this.cleanupEvidenceRepository = cleanupEvidenceRepository;
        this.inspectionRepository = inspectionRepository;
    }

    @GetMapping("/{fileName:.+}")
    @Transactional(readOnly = true)
    public ResponseEntity<Resource> serveFile(@PathVariable String fileName) {
        ReportImage image = imageRepository.findByFileName(fileName).orElse(null);
        com.jalsetu.cleanup.CleanupEvidence cleanup = image == null ? cleanupEvidenceRepository.findByFileName(fileName).orElse(null) : null;
        if (image == null && cleanup == null) throw new ResourceNotFoundException("File not found");
        if (!securityUtils.hasRole(RoleName.ADMIN)) {
            Long currentUserId = securityUtils.getCurrentPrincipal().getId();
            boolean ownsReport = image != null && image.getReport() != null
                    && image.getReport().getReporter().getId().equals(currentUserId);
            boolean ownsLinkedReport = image != null && image.getReport() == null
                    && image.getInspection() != null && image.getInspection().getReport() != null
                    && image.getInspection().getReport().getReporter().getId().equals(currentUserId)
                    || image != null && image.getReport() == null && image.getCorrectiveAction() != null
                    && image.getCorrectiveAction().getReport() != null
                    && image.getCorrectiveAction().getReport().getReporter().getId().equals(currentUserId);
            boolean assignedInspection = image != null && securityUtils.hasRole(RoleName.FIELD_OFFICER)
                    && image.getInspection() != null
                    && image.getInspection().getAssignedOfficer().getId().equals(currentUserId);
            var latestReportInspection = image != null && image.getReport() != null && image.getReport().getId() != null
                    ? inspectionRepository.findFirstByReportIdOrderByCreatedAtDescIdDesc(image.getReport().getId())
                    : java.util.Optional.<com.jalsetu.inspection.Inspection>empty();
            boolean assignedLinkedReport = image != null && securityUtils.hasRole(RoleName.FIELD_OFFICER)
                    && image.getReport() != null && image.getReport().getId() != null
                    && latestReportInspection
                    .map(i -> i.getAssignedOfficer() != null && i.getAssignedOfficer().getId().equals(currentUserId))
                    .orElse(false);
            boolean assignedReport = image != null && securityUtils.hasRole(RoleName.FIELD_OFFICER)
                    && image.getReport() != null && image.getReport().getAssignedOfficer() != null
                    && latestReportInspection.isEmpty()
                    && image.getReport().getAssignedOfficer().getId().equals(currentUserId);
            boolean assignedAction = image != null && securityUtils.hasRole(RoleName.FIELD_OFFICER)
                    && image.getCorrectiveAction() != null
                    && image.getCorrectiveAction().getAssignedOfficer() != null
                    && image.getCorrectiveAction().getAssignedOfficer().getId().equals(currentUserId);
            boolean ownsCleanup = cleanup != null && cleanup.getContribution().getCitizen().getId().equals(currentUserId);
            boolean staffCleanup = cleanup != null && (securityUtils.hasRole(RoleName.FIELD_OFFICER)
                    || securityUtils.hasRole(RoleName.ADMIN));
            if (!ownsReport && !ownsLinkedReport && !assignedInspection && !assignedLinkedReport
                    && !assignedReport && !assignedAction && !ownsCleanup && !staffCleanup) {
                throw new ForbiddenException("You do not have access to this evidence file");
            }
        }
        Resource resource = fileStorageService.loadAsResource(fileName);
        String contentType = cleanup != null ? cleanup.getContentType() : fileName.endsWith(".png") ? MediaType.IMAGE_PNG_VALUE
                : fileName.endsWith(".webp") ? "image/webp"
                : MediaType.IMAGE_JPEG_VALUE;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + fileName + "\"")
                .body(resource);
    }
}
