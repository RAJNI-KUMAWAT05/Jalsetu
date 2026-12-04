package com.jalsetu.notification;

import com.jalsetu.common.Enums.ActionStatus;
import com.jalsetu.common.Enums.InspectionStatus;
import com.jalsetu.common.Enums.NotificationType;
import com.jalsetu.inspection.CorrectiveAction;
import com.jalsetu.inspection.CorrectiveActionRepository;
import com.jalsetu.inspection.Inspection;
import com.jalsetu.inspection.InspectionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
@RequiredArgsConstructor
public class OperationalDeadlineNotifier {
    private static final List<InspectionStatus> OPEN_INSPECTIONS = List.of(
            InspectionStatus.ASSIGNED, InspectionStatus.IN_PROGRESS, InspectionStatus.INFO_REQUESTED,
            InspectionStatus.READY_FOR_REVIEW);
    private static final List<ActionStatus> OPEN_ACTIONS = List.of(ActionStatus.PENDING, ActionStatus.IN_PROGRESS,
            ActionStatus.INFO_REQUESTED, ActionStatus.REJECTED);

    private final InspectionRepository inspectionRepository;
    private final CorrectiveActionRepository actionRepository;
    private final NotificationService notificationService;

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void notifyUpcomingAndOverdueWork() {
        Instant now = Instant.now();
        for (Inspection i : inspectionRepository.findByDeadlineBetweenAndStatusIn(now, now.plus(24, ChronoUnit.HOURS), OPEN_INSPECTIONS)) {
            notificationService.notifyUserOncePerDay(i.getAssignedOfficer(), "Inspection deadline approaching",
                    i.getInspectionCode() + " is due within 24 hours.", NotificationType.DEADLINE_REMINDER, "INSPECTION", i.getId());
        }
        for (Inspection i : inspectionRepository.findByDeadlineBeforeAndStatusIn(now, OPEN_INSPECTIONS)) {
            notificationService.notifyUserOncePerDay(i.getAssignedOfficer(), "Inspection overdue",
                    i.getInspectionCode() + " is overdue.", NotificationType.DEADLINE_REMINDER, "INSPECTION", i.getId());
            notificationService.notifyAdminsOncePerDay("Inspection overdue", i.getInspectionCode() + " is overdue.",
                    NotificationType.DEADLINE_REMINDER, "INSPECTION", i.getId());
        }
        for (CorrectiveAction a : actionRepository.findByDueDateBetweenAndStatusIn(now, now.plus(24, ChronoUnit.HOURS), OPEN_ACTIONS)) {
            notificationService.notifyUserOncePerDay(a.getAssignedOfficer(), "Action deadline approaching",
                    a.getActionCode() + " is due within 24 hours.", NotificationType.DEADLINE_REMINDER, "CORRECTIVE_ACTION", a.getId());
        }
        for (CorrectiveAction a : actionRepository.findByDueDateBeforeAndStatusIn(now, OPEN_ACTIONS)) {
            notificationService.notifyUserOncePerDay(a.getAssignedOfficer(), "Corrective action overdue",
                    a.getActionCode() + " is overdue.", NotificationType.DEADLINE_REMINDER, "CORRECTIVE_ACTION", a.getId());
            notificationService.notifyAdminsOncePerDay("Corrective action overdue", a.getActionCode() + " is overdue.",
                    NotificationType.DEADLINE_REMINDER, "CORRECTIVE_ACTION", a.getId());
        }
    }
}
