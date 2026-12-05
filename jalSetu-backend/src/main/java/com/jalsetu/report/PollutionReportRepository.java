package com.jalsetu.report;

import com.jalsetu.common.Enums.PollutionCategory;
import com.jalsetu.common.Enums.ReportStatus;
import com.jalsetu.common.Enums.Severity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PollutionReportRepository extends JpaRepository<PollutionReport, Long>, JpaSpecificationExecutor<PollutionReport> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PollutionReport r where r.id = :id")
    Optional<PollutionReport> findByIdForUpdate(@Param("id") Long id);
    Optional<PollutionReport> findByReportCode(String reportCode);

    List<PollutionReport> findByWaterBodyIdAndIsIllustrativeFalseAndStatusNot(Long waterBodyId, ReportStatus status);

    @Query("SELECT r.waterBody.id, COUNT(r) FROM PollutionReport r " +
            "WHERE r.waterBody IS NOT NULL AND r.isIllustrative = false AND r.status <> :rejected GROUP BY r.waterBody.id")
    List<Object[]> countEligibleByWaterBody(@Param("rejected") ReportStatus rejected);

    @Query("SELECT r.status, COUNT(r) FROM PollutionReport r WHERE r.isIllustrative = false GROUP BY r.status")
    List<Object[]> countGroupedByStatus();

    @Query("SELECT r.category, COUNT(r) FROM PollutionReport r WHERE r.isIllustrative = false GROUP BY r.category")
    List<Object[]> countGroupedByCategory();

    @Query("SELECT r.severity, COUNT(r) FROM PollutionReport r WHERE r.isIllustrative = false GROUP BY r.severity")
    List<Object[]> countGroupedBySeverity();

    @Query("SELECT r.waterBody.name, COUNT(r) FROM PollutionReport r " +
            "WHERE r.isIllustrative = false AND r.waterBody IS NOT NULL GROUP BY r.waterBody.name ORDER BY COUNT(r) DESC")
    List<Object[]> countGroupedByWaterBody();

    @Query("SELECT r.createdAt FROM PollutionReport r WHERE r.createdAt >= :since AND r.isIllustrative = false")
    List<Instant> findCreatedAtSince(@Param("since") Instant since);

    long countByStatus(ReportStatus status);
    long countByCategory(PollutionCategory category);
    List<PollutionReport> findTop10ByOrderByCreatedAtDesc();
    List<PollutionReport> findByReporterIdOrderByCreatedAtDesc(Long reporterId);
}
