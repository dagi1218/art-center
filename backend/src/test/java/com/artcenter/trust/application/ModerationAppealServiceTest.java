package com.artcenter.trust.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.AuctionModerationPort;
import com.artcenter.communication.domain.Message;
import com.artcenter.communication.infrastructure.MessageRepository;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.infrastructure.AccountLifecycleEventRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.trust.domain.ModerationAction;
import com.artcenter.trust.domain.ModerationAppealStatus;
import com.artcenter.trust.domain.ModerationAppeal;
import com.artcenter.trust.domain.ModerationEnforcement;
import com.artcenter.trust.domain.ReportTargetType;
import com.artcenter.trust.infrastructure.ModerationAppealRepository;
import com.artcenter.trust.infrastructure.ModerationEnforcementRepository;
import com.artcenter.trust.infrastructure.TransactionReviewRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ModerationAppealServiceTest {

    @Mock private ModerationAppealRepository appealRepository;
    @Mock private ModerationEnforcementRepository enforcementRepository;
    @Mock private CurrentUserPort currentUserPort;
    @Mock private ArtworkRepository artworkRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private TransactionReviewRepository reviewRepository;
    @Mock private AuctionRepository auctionRepository;
    @Mock private UserAccountRepository userAccountRepository;
    @Mock private AccountLifecycleEventRepository accountLifecycleEventRepository;
    @Mock private AuctionModerationPort auctionModerationPort;
    @Mock private AuditTrailPort auditTrailPort;
    @Mock private ApplicationEventPublisher eventPublisher;
    @InjectMocks private ModerationAppealService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID targetId = UUID.randomUUID();

    private AuthenticatedUserSummary user(String role) {
        return new AuthenticatedUserSummary(userId, "user@example.com", true, true, "ACTIVE", Set.of(role));
    }

    @Test
    void affectedMessageSenderCanSubmitAppealAndReceivesPendingHistory() {
        ModerationEnforcement enforcement = new ModerationEnforcement(UUID.randomUUID(), UUID.randomUUID(),
                ModerationAction.HIDE_MESSAGE, ReportTargetType.MESSAGE, targetId, "Policy violation.");
        UUID enforcementId = enforcement.getId();
        Message message = mock(Message.class);
        when(message.getSenderId()).thenReturn(userId);
        when(currentUserPort.requireCurrentUser()).thenReturn(user("USER"));
        when(enforcementRepository.findById(enforcementId)).thenReturn(Optional.of(enforcement));
        when(messageRepository.findById(targetId)).thenReturn(Optional.of(message));
        when(appealRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        var response = service.submit(enforcementId, "I believe this message was misinterpreted.");

        assertThat(response.appellantId()).isEqualTo(userId);
        assertThat(response.enforcementId()).isEqualTo(enforcement.getId());
        assertThat(response.status()).isEqualTo(ModerationAppealStatus.PENDING);
        verify(auditTrailPort).record(eq(userId), eq("MODERATION_APPEAL_SUBMITTED"), anyString(),
                eq(enforcementId.toString()), isNull(), eq("PENDING"), anyString());
        verify(eventPublisher).publishEvent(any(Object.class));
    }

    @Test
    void unrelatedUserCannotSubmitAppealForEnforcement() {
        ModerationEnforcement enforcement = new ModerationEnforcement(UUID.randomUUID(), UUID.randomUUID(),
                ModerationAction.HIDE_MESSAGE, ReportTargetType.MESSAGE, targetId, "Policy violation.");
        UUID enforcementId = enforcement.getId();
        Message message = mock(Message.class);
        when(message.getSenderId()).thenReturn(UUID.randomUUID());
        when(currentUserPort.requireCurrentUser()).thenReturn(user("USER"));
        when(enforcementRepository.findById(enforcementId)).thenReturn(Optional.of(enforcement));
        when(messageRepository.findById(targetId)).thenReturn(Optional.of(message));

        assertThatThrownBy(() -> service.submit(enforcementId, "I want to appeal."))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Only the user affected");

        verify(appealRepository, never()).save(any());
    }

    @Test
    void nonAdminCannotReadAppealQueue() {
        when(currentUserPort.requireCurrentUser()).thenReturn(user("USER"));

        assertThatThrownBy(() -> service.getQueue(null))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("authorized reviewers");

        verifyNoInteractions(appealRepository);
    }

        @Test
        void adminOverturnRestoresMessageAndRecordsReason() {
        UUID reviewerId = UUID.randomUUID();
        ModerationEnforcement enforcement = new ModerationEnforcement(UUID.randomUUID(), UUID.randomUUID(),
            ModerationAction.HIDE_MESSAGE, ReportTargetType.MESSAGE, targetId, "Policy violation.");
        ModerationAppeal appeal = new ModerationAppeal(enforcement.getId(), userId,
            "The message was quoted for context.");
        UUID appealId = appeal.getId();
        Message message = mock(Message.class);
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
            reviewerId, "admin@example.com", true, true, "ACTIVE", Set.of("ADMIN")));
        when(appealRepository.findByIdForUpdate(appealId)).thenReturn(Optional.of(appeal));
        when(enforcementRepository.findById(enforcement.getId())).thenReturn(Optional.of(enforcement));
        when(messageRepository.findByIdForUpdate(targetId)).thenReturn(Optional.of(message));
        when(appealRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        var response = service.decide(appealId, ModerationAppealStatus.OVERTURNED,
            "The original context was incomplete; the decision is reversed.");

        assertThat(response.status()).isEqualTo(ModerationAppealStatus.OVERTURNED);
        assertThat(response.reviewerId()).isEqualTo(reviewerId);
        assertThat(response.reviewerReason()).contains("decision is reversed");
        verify(message).restoreAfterModerationAppeal();
        verify(messageRepository).save(message);
        verify(auditTrailPort).record(eq(reviewerId), eq("MODERATION_APPEAL_OVERTURNED"),
            eq("MODERATION_APPEAL"), eq(appeal.getId().toString()), eq("PENDING"),
            eq("OVERTURNED"), contains("decision is reversed"));
        }
}
