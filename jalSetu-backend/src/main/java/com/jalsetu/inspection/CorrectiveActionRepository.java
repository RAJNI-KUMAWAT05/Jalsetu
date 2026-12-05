package com.jalsetu.inspection;

import com.jalsetu.common.Enums.ActionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.time.Instant;
import java.util.Collection;

public interface CorrectiveActionRepository extends JpaRepository<CorrectiveAction, Long> {
    Optional<CorrectiveAction> findByActionCode(String actionCode);
    List<CorrectiveAction> findByReportIdOrderByCreatedAtAsc(Long reportId);
    List<CorrectiveAction> findByInspectionIdOrderByCreatedAtAsc(Long inspectionId);

    @Query("""
            SELECT ca FROM CorrectiveAction ca
            LEFT JOIN FETCH ca.report
            LEFT JOIN FETCH ca.inspection
            LEFT JOIN FETCH ca.assignedOfficer
            WHERE (:officerId IS NULL
                OR ca.assignedOfficer.id = :officerId)
              AND (:status IS NULL OR ca.status = :status)
              AND (:reportId IS NULL OR ca.report.id = :reportId)
            """)
    Page<CorrectiveAction> searchActions(@Param("officerId") Long officerId,
                                         @Param("status") ActionStatus status,
                                         @Param("reportId") Long reportId, Pageable pageable);

    @Query("SELECT ca.status, COUNT(ca) FROM CorrectiveAction ca GROUP BY ca.status")
    List<Object[]> countGroupedByStatus();

    long countByStatus(ActionStatus status);
    List<CorrectiveAction> findByDueDateBetweenAndStatusIn(Instant from, Instant to, Collection<ActionStatus> statuses);
    List<CorrectiveAction> findByDueDateBeforeAndStatusIn(Instant dueDate, Collection<ActionStatus> statuses);
    long countByAssignedOfficerIdAndStatus(Long officerId, ActionStatus status);
    long countByAssignedOfficerIdAndDueDateBeforeAndStatusIn(Long officerId, Instant dueDate, Collection<ActionStatus> statuses);
    long countByDueDateBeforeAndStatusIn(Instant dueDate, Collection<ActionStatus> statuses);

    @Query("SELECT ca.assignedOfficer.id, ca.status, COUNT(ca) FROM CorrectiveAction ca WHERE ca.assignedOfficer IS NOT NULL GROUP BY ca.assignedOfficer.id, ca.status")
    List<Object[]> workloadByOfficerAndStatus();
}
