package com.jalsetu.cleanup;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface RewardTransactionRepository extends JpaRepository<RewardTransaction,Long> {
 List<RewardTransaction> findByCitizenIdOrderByCreatedAtDesc(Long citizenId);
 @Query("select coalesce(sum(r.credits), 0) from RewardTransaction r where r.citizen.id = :citizenId")
 long sumCreditsByCitizenId(@Param("citizenId") Long citizenId);
 @Query("select coalesce(sum(r.credits), 0) from RewardTransaction r")
 long sumAllCredits();
}
