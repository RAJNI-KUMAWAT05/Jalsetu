package com.jalsetu.report;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import com.jalsetu.common.Enums.EvidenceType;

public interface ReportImageRepository extends JpaRepository<ReportImage, Long> {
    List<ReportImage> findByReportId(Long reportId);
    List<ReportImage> findByInspectionId(Long inspectionId);
    List<ReportImage> findByCorrectiveActionId(Long actionId);
    List<ReportImage> findByReportIdAndEvidenceType(Long reportId, EvidenceType evidenceType);
    Optional<ReportImage> findByReportIdAndEvidenceTypeAndSha256(Long reportId, EvidenceType evidenceType, String sha256);
    Optional<ReportImage> findByFileName(String fileName);
}
