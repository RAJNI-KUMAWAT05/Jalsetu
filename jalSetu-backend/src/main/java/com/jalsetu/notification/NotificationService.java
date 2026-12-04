package com.jalsetu.notification;

import com.jalsetu.auth.SecurityUtils;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.Enums.NotificationType;
import com.jalsetu.common.Enums.RoleName;
import com.jalsetu.common.ForbiddenException;
import com.jalsetu.common.PageResponse;
import com.jalsetu.common.ResourceNotFoundException;
import com.jalsetu.notification.NotificationDtos.NotificationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SecurityUtils securityUtils;

    @Transactional
    public void notifyUser(User user, String title, String message, NotificationType type,
                           String referenceType, Long referenceId) {
        notifyUserAfter(user, title, message, type, referenceType, referenceId, Instant.now().minus(2, ChronoUnit.MINUTES));
    }

    @Transactional
    public void notifyUserOncePerDay(User user, String title, String message, NotificationType type,
                                     String referenceType, Long referenceId) {
        notifyUserAfter(user, title, message, type, referenceType, referenceId, Instant.now().minus(20, ChronoUnit.HOURS));
    }

    private void notifyUserAfter(User user, String title, String message, NotificationType type,
                                 String referenceType, Long referenceId, Instant cutoff) {
        if (user == null) return;
        if (notificationRepository.existsByUserIdAndTypeAndReferenceTypeAndReferenceIdAndTitleAndCreatedAtAfter(
                user.getId(), type, referenceType, referenceId, title, cutoff)) return;
        Notification notification = Notification.builder()
                .user(user)
                .title(title)
                .message(message)
                .type(type)
                .referenceType(referenceType)
                .referenceId(referenceId)
                .isRead(false)
                .build();
        notificationRepository.save(notification);
    }

    @Transactional
    public void notifyAdmins(String title, String message, NotificationType type,
                             String referenceType, Long referenceId) {
        List<User> admins = userRepository.findByRoleNameAndActiveTrue(RoleName.ADMIN);
        for (User admin : admins) {
            notifyUser(admin, title, message, type, referenceType, referenceId);
        }
    }

    @Transactional
    public void notifyAdminsOncePerDay(String title, String message, NotificationType type,
                                       String referenceType, Long referenceId) {
        List<User> admins = userRepository.findByRoleNameAndActiveTrue(RoleName.ADMIN);
        for (User admin : admins) {
            notifyUserOncePerDay(admin, title, message, type, referenceType, referenceId);
        }
    }

    public PageResponse<NotificationResponse> getMyNotifications(Pageable pageable) {
        Long userId = securityUtils.getCurrentPrincipal().getId();
        Page<NotificationResponse> page = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(NotificationResponse::from);
        return PageResponse.from(page);
    }

    public long getUnreadCount() {
        Long userId = securityUtils.getCurrentPrincipal().getId();
        return notificationRepository.countByUserIdAndIsReadFalse(userId);
    }

    @Transactional
    public NotificationResponse markAsRead(Long id) {
        Long userId = securityUtils.getCurrentPrincipal().getId();
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        if (!notification.getUser().getId().equals(userId)) {
            throw new ForbiddenException("You cannot modify another user's notification");
        }
        notification.setIsRead(true);
        return NotificationResponse.from(notificationRepository.save(notification));
    }

    @Transactional
    public void markAllAsRead() {
        Long userId = securityUtils.getCurrentPrincipal().getId();
        notificationRepository.markAllReadForUser(userId);
    }
}
