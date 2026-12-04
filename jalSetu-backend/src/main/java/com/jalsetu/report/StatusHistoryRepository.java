package com.jalsetu.report;

import com.jalsetu.common.Enums.EntityType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StatusHistoryRepository extends JpaRepository<StatusHistory, Long> {

    @Query("""
            SELECT sh FROM StatusHistory sh
            LEFT JOIN FETCH sh.changedBy
            WHERE sh.entityType = :entityType AND sh.entityId = :entityId
            ORDER BY sh.createdAt ASC
            """)
    List<StatusHistory> findByEntityTypeAndEntityIdOrderByCreatedAtAsc(
            @Param("entityType") EntityType entityType,
            @Param("entityId") Long entityId);

    List<StatusHistory> findByEntityTypeAndToStatus(com.jalsetu.common.Enums.EntityType entityType, String toStatus);
}
