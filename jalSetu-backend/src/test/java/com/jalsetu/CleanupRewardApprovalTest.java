package com.jalsetu;

import com.jalsetu.auth.SecurityUtils;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.cleanup.*;
import com.jalsetu.common.ConflictException;
import com.jalsetu.common.Enums.RoleName;
import com.jalsetu.common.ForbiddenException;
import com.jalsetu.notification.NotificationService;
import com.jalsetu.report.FileStorageService;
import com.jalsetu.report.StatusHistoryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CleanupRewardApprovalTest {
    private final CleanupContributionRepository contributions = mock(CleanupContributionRepository.class);
    private final CleanupEvidenceRepository evidence = mock(CleanupEvidenceRepository.class);
    private final RewardTransactionRepository rewards = mock(RewardTransactionRepository.class);
    private final SecurityUtils security = mock(SecurityUtils.class);
    private final UserRepository users = mock(UserRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final StatusHistoryRepository history = mock(StatusHistoryRepository.class);
    private final CleanupContributionController controller = new CleanupContributionController(
            contributions, evidence, rewards, security, users, storage, notifications, history);

    @AfterEach void clearSecurity() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void approvalLocksContributionAndIssuesOnlyOneReward() {
        User citizen = user(1L, "Citizen");
        User officer = user(2L, "Officer");
        CleanupContribution contribution = contribution(citizen, officer);
        when(contributions.findByIdForUpdate(7L)).thenReturn(Optional.of(contribution));
        when(security.getCurrentUser()).thenReturn(officer);
        when(security.hasRole(RoleName.FIELD_OFFICER)).thenReturn(true);
        when(evidence.findByContributionIdOrderByCreatedAtAsc(7L)).thenReturn(List.of());

        controller.review(7L, new CleanupContributionController.ReviewRequest("APPROVED", null));

        assertThat(contribution.getStatus()).isEqualTo("APPROVED");
        assertThat(contribution.getCreditsAwarded()).isEqualTo(100);
        assertThat(contribution.getReviewedBy()).isSameAs(officer);
        assertThat(contribution.getReviewedAt()).isNotNull();
        verify(contributions).findByIdForUpdate(7L);
        verify(rewards, times(1)).save(any(RewardTransaction.class));
        var historyCaptor = org.mockito.ArgumentCaptor.forClass(com.jalsetu.report.StatusHistory.class);
        verify(history, times(2)).save(historyCaptor.capture());
        assertThat(historyCaptor.getAllValues()).anySatisfy(row -> {
            assertThat(row.getEntityType()).isEqualTo(com.jalsetu.common.Enums.EntityType.CLEANUP);
            assertThat(row.getToStatus()).isEqualTo("APPROVED");
            assertThat(row.getRemarks()).isEqualTo("100 reward credits issued");
        });

        assertThatThrownBy(() -> controller.review(7L,
                new CleanupContributionController.ReviewRequest("APPROVED", null)))
                .isInstanceOf(ConflictException.class);
        verify(rewards, times(1)).save(any(RewardTransaction.class));
    }

    @Test
    void onlyAssignedOfficerCanReviewAndRejectionRequiresReason() {
        User citizen = user(1L, "Citizen");
        User assigned = user(2L, "Assigned");
        User other = user(3L, "Other");
        CleanupContribution contribution = contribution(citizen, assigned);
        when(contributions.findByIdForUpdate(8L)).thenReturn(Optional.of(contribution));
        when(security.getCurrentUser()).thenReturn(other);
        when(security.hasRole(RoleName.FIELD_OFFICER)).thenReturn(true);

        assertThatThrownBy(() -> controller.review(8L,
                new CleanupContributionController.ReviewRequest("APPROVED", null)))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(rewards);

        when(security.getCurrentUser()).thenReturn(assigned);
        assertThatThrownBy(() -> controller.review(8L,
                new CleanupContributionController.ReviewRequest("REJECTED", " ")))
                .isInstanceOf(com.jalsetu.common.BadRequestException.class);
        verifyNoInteractions(rewards);
    }

    private static CleanupContribution contribution(User citizen, User officer) {
        return CleanupContribution.builder().id(7L).citizen(citizen).assignedOfficer(officer)
                .description("Verified cleanup evidence").locationText("Lake shore")
                .latitude(23.2).longitude(77.4).status("PENDING").creditsAwarded(0).build();
    }

    private static User user(Long id, String name) {
        return User.builder().id(id).fullName(name).email(name.toLowerCase() + "@example.test")
                .passwordHash("not-used").active(true).build();
    }
}
