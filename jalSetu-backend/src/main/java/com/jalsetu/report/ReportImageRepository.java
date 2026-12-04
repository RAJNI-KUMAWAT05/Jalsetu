package com.jalsetu.report;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReportImageRepository extends JpaRepository<ReportImage, Long> {
    List<ReportImage> findByReportId(Long reportId);
    List<ReportImage> findByInspectionId(Long inspectionId);
    List<ReportImage> findByCorrectiveActionId(Long actionId);
    Optional<ReportImage> findByFileName(String fileName);
}
