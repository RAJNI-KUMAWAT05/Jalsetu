package com.jalsetu.cleanup;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface CleanupEvidenceRepository extends JpaRepository<CleanupEvidence,Long> {
 List<CleanupEvidence> findByContributionIdOrderByCreatedAtAsc(Long id);
 Optional<CleanupEvidence> findByFileName(String fileName);
}
