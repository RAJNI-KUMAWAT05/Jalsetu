package com.jalsetu.inspection;

import com.jalsetu.common.Enums.InspectionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Collection;

public interface InspectionRepository extends JpaRepository<Inspection, Long> {
    Optional<Inspection> findByInspectionCode(String inspectionCode);

    @Query("""
            SELECT i FROM Inspection i
            LEFT JOIN FETCH i.report
            LEFT JOIN FETCH i.waterBody
            LEFT JOIN FETCH i.assignedOfficer
            LEFT JOIN FETCH i.createdBy
            WHERE (:officerId IS NULL OR i.assignedOfficer.id = :officerId)
              AND (:status IS NULL OR i.status = :status)
              AND (:reportId IS NULL OR i.report.id = :reportId)
            """)
    Page<Inspection> searchInspections(
            @Param("officerId") Long officerId,
            @Param("status") InspectionStatus status,
            @Param("reportId") Long reportId,
            Pageable pageable);

    @Query("SELECT i.status, COUNT(i) FROM Inspection i GROUP BY i.status")
    List<Object[]> countGroupedByStatus();

    @Query("SELECT i.createdAt FROM Inspection i WHERE i.createdAt >= :since")
    List<Instant> findCreatedAtSince(@Param("since") Instant since);

    long countByStatus(InspectionStatus status);
    List<Inspection> findByAssignedOfficerId(Long officerId);
    List<Inspection> findByReportIdOrderByCreatedAtDesc(Long reportId);
    Optional<Inspection> findFirstByReportIdOrderByCreatedAtDescIdDesc(Long reportId);
    List<Inspection> findByDeadlineBetweenAndStatusIn(Instant from, Instant to, Collection<InspectionStatus> statuses);
    List<Inspection> findByDeadlineBeforeAndStatusIn(Instant deadline, Collection<InspectionStatus> statuses);
    long countByAssignedOfficerIdAndStatus(Long officerId, InspectionStatus status);
    long countByAssignedOfficerIdAndDeadlineBeforeAndStatusIn(Long officerId, Instant deadline, Collection<InspectionStatus> statuses);
    long countByDeadlineBeforeAndStatusIn(Instant deadline, Collection<InspectionStatus> statuses);

    @Query("SELECT i.assignedOfficer.id, i.status, COUNT(i) FROM Inspection i GROUP BY i.assignedOfficer.id, i.status")
    List<Object[]> workloadByOfficerAndStatus();

    @Query("SELECT COUNT(i) FROM Inspection i WHERE i.waterBody.id = :waterBodyId " +
            "AND i.status IN :statuses AND i.findings IS NOT NULL AND LENGTH(TRIM(i.findings)) > 0")
    long countVerifiedFindingsByWaterBody(@Param("waterBodyId") Long waterBodyId,
                                           @Param("statuses") Collection<InspectionStatus> statuses);
}
