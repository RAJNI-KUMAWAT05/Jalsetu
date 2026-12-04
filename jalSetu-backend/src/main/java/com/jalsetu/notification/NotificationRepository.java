package com.jalsetu.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.jalsetu.common.Enums.NotificationType;
import java.time.Instant;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    Page<Notification> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
    long countByUserIdAndIsReadFalse(Long userId);
    boolean existsByUserIdAndTypeAndReferenceTypeAndReferenceIdAndTitleAndCreatedAtAfter(
            Long userId, NotificationType type, String referenceType, Long referenceId, String title, Instant after);
    boolean existsByUserIdAndTypeAndReferenceTypeAndReferenceId(
            Long userId, NotificationType type, String referenceType, Long referenceId);

    @Modifying
    @Query("UPDATE Notification n SET n.isRead = true WHERE n.user.id = :userId AND n.isRead = false")
    int markAllReadForUser(@Param("userId") Long userId);
}
