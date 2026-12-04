package com.jalsetu.notification;

import com.jalsetu.common.Enums.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

public class NotificationDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationResponse {
        private Long id;
        private String title;
        private String message;
        private NotificationType type;
        private String referenceType;
        private Long referenceId;
        private Boolean isRead;
        private Instant createdAt;

        public static NotificationResponse from(Notification n) {
            return NotificationResponse.builder()
                    .id(n.getId())
                    .title(n.getTitle())
                    .message(n.getMessage())
                    .type(n.getType())
                    .referenceType(n.getReferenceType())
                    .referenceId(n.getReferenceId())
                    .isRead(n.getIsRead())
                    .createdAt(n.getCreatedAt())
                    .build();
        }
    }
}
