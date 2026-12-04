package com.jalsetu.cleanup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
public interface CleanupContributionRepository extends JpaRepository<CleanupContribution,Long> {
 List<CleanupContribution> findByCitizenIdOrderByCreatedAtDesc(Long citizenId);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select c from CleanupContribution c where c.id = :id")
 java.util.Optional<CleanupContribution> findByIdForUpdate(@Param("id") Long id);
 List<CleanupContribution> findByAssignedOfficerIdOrderByCreatedAtDesc(Long officerId);
 long countByAssignedOfficerIdAndStatus(Long officerId, String status);
 long countByCitizenIdAndStatus(Long citizenId, String status);
 long countByStatus(String status);
}
