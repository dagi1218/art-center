package com.artcenter.communication.application;

import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.identity.application.ArtistApplicationDecisionEvent;
import com.artcenter.identity.application.ArtistApplicationSubmittedEvent;
import com.artcenter.identity.application.CuratorApplicationSubmittedEvent;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.application.ArtistInvitationAcceptedEvent;
import com.artcenter.identity.application.ArtistInvitationIssuedEvent;
import com.artcenter.identity.application.UserLookupPort;
import com.artcenter.auction.application.AuctionLifecycleEvent;
import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionOutcome;
import com.artcenter.auction.domain.BidStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.BidRepository;
import com.artcenter.exhibition.application.ExhibitionLifecycleEvent;
import com.artcenter.communication.application.LifecycleNotificationType;
import com.artcenter.common.config.CorrelationIdFilter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Objects;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Listens for domain events across ArtCenter subsystems and safely delegates
 * notification creation so failures never abort originating operations (ART-92, FR-NOT-001).
 */
@Component
public class PlatformNotificationEventListener {

    private static final Logger log = LoggerFactory.getLogger(PlatformNotificationEventListener.class);

    private final NotificationGenerationPort notificationGenerationPort;
    private final UserLookupPort userLookupPort;

    private final NotificationFailureTrackingService failureTrackingService;
    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;

    @Autowired
    public PlatformNotificationEventListener(
            NotificationGenerationPort notificationGenerationPort,
            UserLookupPort userLookupPort,
            NotificationFailureTrackingService failureTrackingService,
            AuctionRepository auctionRepository,
            BidRepository bidRepository
    ) {
        this.notificationGenerationPort = notificationGenerationPort;
        this.userLookupPort = userLookupPort;
        this.failureTrackingService = failureTrackingService;
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
    }

    public PlatformNotificationEventListener(
            NotificationGenerationPort notificationGenerationPort,
            UserLookupPort userLookupPort,
            NotificationFailureTrackingService failureTrackingService
    ) {
        this(notificationGenerationPort, userLookupPort, failureTrackingService, null, null);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPlatformNotification(PlatformNotificationEvent event) {
        if (event == null) {
            return;
        }
        safelyGenerate(new GenerateNotificationCommand(
                event.recipientId(),
                event.category(),
                event.title(),
                event.body(),
                event.sourceEventType(),
                event.sourceEventId()
        ));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAuctionLifecycle(AuctionLifecycleEvent event) {
        if (event == null || event.eventId() == null || event.auctionId() == null || event.type() == null) {
            return;
        }
        if (auctionRepository == null || bidRepository == null) {
            throw new IllegalStateException("Auction notification repositories are not configured.");
        }

        boolean directRecipientEvent = event.type() == LifecycleNotificationType.AUCTION_OUTBID
                || event.type() == LifecycleNotificationType.PAYMENT_DEADLINE;
        Auction auction = directRecipientEvent
                ? null
                : auctionRepository.findById(event.auctionId()).orElse(null);
        if (!directRecipientEvent && auction == null) {
            return;
        }

        Set<UUID> bidders = event.type() == LifecycleNotificationType.AUCTION_CLOSED
                || event.type() == LifecycleNotificationType.AUCTION_CLOSING_SOON
                || event.type() == LifecycleNotificationType.BID_SUBMISSION_DEADLINE
                ? new LinkedHashSet<>(bidRepository.findDistinctBidderIdByAuctionIdAndStatus(
                        event.auctionId(), BidStatus.ACTIVE))
                : new LinkedHashSet<>();
        Set<UUID> recipients = new LinkedHashSet<>();
        LifecycleNotificationType type = event.type();
        switch (type) {
            case AUCTION_CREATED, AUCTION_SCHEDULED, AUCTION_OPENED -> recipients.add(auction.getArtistId());
            case AUCTION_CLOSING_SOON, BID_SUBMISSION_DEADLINE -> recipients.addAll(bidders);
            case AUCTION_OUTBID, PAYMENT_DEADLINE -> {
                if (event.recipientId() != null) {
                    recipients.add(event.recipientId());
                }
            }
            case AUCTION_CLOSED -> {
                recipients.add(auction.getArtistId());
                recipients.addAll(bidders);
            }
            default -> {
                log.warn("Unsupported auction lifecycle notification type: {}", type);
                return;
            }
        }
        if (type == LifecycleNotificationType.AUCTION_CLOSING_SOON
                || type == LifecycleNotificationType.BID_SUBMISSION_DEADLINE) {
            recipients.forEach(recipientId -> notifyLifecycleRecipient(
                    recipientId,
                    type,
                    event.eventId(),
                    event.auctionId(),
                    event.correlationId(),
                    event.leadTimeSeconds()
            ));
        } else {
            generateLifecycleNotifications(recipients, type, event.eventId(), event.auctionId(), event.correlationId());
        }

        if (type == LifecycleNotificationType.AUCTION_CLOSED) {
            if (auction.getOutcome() == AuctionOutcome.BID_WON || auction.getOutcome() == AuctionOutcome.BUY_NOW) {
                notifyLifecycleRecipient(auction.getWinnerId(), LifecycleNotificationType.AUCTION_WINNER,
                        event.eventId(), auction.getId(), event.correlationId());
                bidders.stream()
                        .filter(bidderId -> !bidderId.equals(auction.getWinnerId()))
                        .forEach(bidderId -> notifyLifecycleRecipient(
                                bidderId, LifecycleNotificationType.AUCTION_OUTBID,
                                event.eventId(), auction.getId(), event.correlationId()));
            } else if (bidders.isEmpty()) {
                notifyLifecycleRecipient(auction.getArtistId(), LifecycleNotificationType.AUCTION_NO_SALE,
                        event.eventId(), auction.getId(), event.correlationId());
            } else {
                LifecycleNotificationType outcomeType = bidRepository
                        .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                                auction.getId(), BidStatus.ACTIVE)
                        .isPresent()
                        ? LifecycleNotificationType.AUCTION_RESERVE_NOT_MET
                        : LifecycleNotificationType.AUCTION_NO_SALE;
                notifyLifecycleRecipient(
                        auction.getArtistId(), outcomeType, event.eventId(), auction.getId(), event.correlationId());
                generateLifecycleNotifications(bidders, outcomeType, event.eventId(), auction.getId(), event.correlationId());
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onExhibitionLifecycle(ExhibitionLifecycleEvent event) {
        if (event == null || event.eventId() == null || event.exhibitionId() == null || event.type() == null) {
            return;
        }
        if (event.type().category() != NotificationCategory.EXHIBITIONS) {
            log.warn("Rejected non-exhibition notification type from exhibition source: {}", event.type());
            return;
        }
        generateLifecycleNotifications(
                new LinkedHashSet<>(event.recipientIds()),
                event.type(),
                event.eventId(),
                event.exhibitionId(),
                event.correlationId()
        );
    }

    private void generateLifecycleNotifications(
            Set<UUID> recipients,
            LifecycleNotificationType type,
            UUID eventId,
            UUID entityId,
            String correlationId
    ) {
        recipients.stream()
                .filter(Objects::nonNull)
                .distinct()
                .forEach(recipientId -> notifyLifecycleRecipient(
                        recipientId, type, eventId, entityId, correlationId));
    }

    private void notifyLifecycleRecipient(
            UUID recipientId,
            LifecycleNotificationType type,
            UUID eventId,
            UUID entityId,
            String correlationId
    ) {
        notifyLifecycleRecipient(recipientId, type, eventId, entityId, correlationId, null);
    }

    private void notifyLifecycleRecipient(
            UUID recipientId,
            LifecycleNotificationType type,
            UUID eventId,
            UUID entityId,
            String correlationId,
            Long leadTimeSeconds
    ) {
        if (recipientId == null) {
            return;
        }
        String body = type.body();
        if (leadTimeSeconds != null) {
            String leadTime = formatLeadTime(leadTimeSeconds);
            body = body.replace("{leadTime}", leadTime);
        }
        safelyGenerate(new GenerateNotificationCommand(
                recipientId,
                type.category(),
                type.title(),
                body,
                type.name(),
                eventId.toString(),
                entityId.toString(),
                correlationId == null
                        ? Objects.requireNonNullElse(MDC.get(CorrelationIdFilter.MDC_KEY), eventId.toString())
                        : correlationId,
                type.templateVersion(),
                type.mandatory()
        ));
    }

    private String formatLeadTime(long seconds) {
        java.time.Duration duration = java.time.Duration.ofSeconds(seconds);
        if (duration.toDays() > 0) {
            return duration.toDays() + (duration.toDays() == 1 ? " day" : " days");
        }
        if (duration.toHours() > 0) {
            return duration.toHours() + (duration.toHours() == 1 ? " hour" : " hours");
        }
        if (duration.toMinutes() > 0) {
            return duration.toMinutes() + (duration.toMinutes() == 1 ? " minute" : " minutes");
        }
        return seconds + (seconds == 1 ? " second" : " seconds");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMessageCreated(MessageCreatedEvent event) {
        if (event == null || event.messageId() == null || event.recipientIds() == null) {
            return;
        }
        event.recipientIds().stream()
                .filter(Objects::nonNull)
                .filter(recipientId -> !recipientId.equals(event.senderId()))
                .distinct()
                .forEach(recipientId -> safelyGenerate(new GenerateNotificationCommand(
                        recipientId,
                        NotificationCategory.MESSAGES,
                        "New direct message",
                        "You received a new direct message in your ArtCenter inbox.",
                        "MESSAGE_CREATED",
                        event.messageId().toString()
                )));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArtistApplicationSubmitted(ArtistApplicationSubmittedEvent event) {
        if (event == null || event.applicationId() == null || event.applicantId() == null) {
            return;
        }
        safelyGenerate(new GenerateNotificationCommand(
                event.applicantId(),
                NotificationCategory.SECURITY,
                "Artist application submitted",
                "Your artist authorization application is now pending review.",
                "ARTIST_APPLICATION_SUBMITTED",
                event.applicationId().toString()
        ));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArtistApplicationDecision(ArtistApplicationDecisionEvent event) {
        if (event == null || event.applicationId() == null || event.applicantId() == null || event.decision() == null) {
            return;
        }
        boolean approved = event.decision() == ApplicationStatus.APPROVED;
        String title = approved ? "Artist application approved" : "Artist application rejected";
        String body = approved
                ? "Congratulations! Your artist authorization has been approved."
                : "Your artist application was rejected: "
                        + (event.note() == null ? "See reviewer feedback in your dashboard." : event.note());
        String eventId = event.applicationId() + ":" + (event.reviewedAt() == null ? event.decision().name() : event.reviewedAt().toEpochMilli());
        safelyGenerate(new GenerateNotificationCommand(
                event.applicantId(),
                NotificationCategory.SECURITY,
                title,
                body,
                "ARTIST_APPLICATION_" + event.decision().name(),
                eventId
        ));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCuratorApplicationSubmitted(CuratorApplicationSubmittedEvent event) {
        if (event == null || event.applicationId() == null || event.applicantId() == null) {
            return;
        }
        safelyGenerate(new GenerateNotificationCommand(
                event.applicantId(),
                NotificationCategory.SECURITY,
                "Curator application submitted",
                "Your curator authorization application is now queued for administrative review.",
                "CURATOR_APPLICATION_SUBMITTED",
                event.applicationId().toString()
        ));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArtistInvitationAccepted(ArtistInvitationAcceptedEvent event) {
        if (event == null || event.invitationId() == null || event.acceptedByUserId() == null) {
            return;
        }
        safelyGenerate(new GenerateNotificationCommand(
                event.acceptedByUserId(),
                NotificationCategory.SECURITY,
                "Artist invitation accepted",
                "Your artist onboarding invitation has been linked to your account.",
                "ARTIST_INVITATION_ACCEPTED",
                event.invitationId().toString()
        ));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArtistInvitationIssued(ArtistInvitationIssuedEvent event) {
        if (event == null || event.invitationId() == null || event.inviteeEmail() == null) {
            return;
        }
        try {
            userLookupPort.findUserIdByEmail(event.inviteeEmail())
                    .ifPresent(recipientId -> safelyGenerate(new GenerateNotificationCommand(
                            recipientId,
                            NotificationCategory.SECURITY,
                            "Artist onboarding invitation received",
                            "You have received an artist onboarding invitation on ArtCenter.",
                            "ARTIST_INVITATION_ISSUED",
                            event.invitationId().toString()
                    )));
        } catch (RuntimeException ex) {
            log.error(
                    "Notification recipient resolution failed: eventType=ARTIST_INVITATION_ISSUED, exceptionType={}",
                    ex.getClass().getSimpleName()
            );

            try {
                failureTrackingService.record("ARTIST_INVITATION_ISSUED", ex);
            } catch (RuntimeException trackingException) {
                log.error(
                        "Could not persist notification failure: eventType=ARTIST_INVITATION_ISSUED, exceptionType={}",
                        trackingException.getClass().getSimpleName()
                );
            }
        }
    }

    private void safelyGenerate(GenerateNotificationCommand command) {
        try {
            notificationGenerationPort.generate(command);
        } catch (RuntimeException ex) {
            log.error(
                    "Notification generation failed: eventType={}, exceptionType={}",
                    command.sourceEventType(),
                    ex.getClass().getSimpleName()
            );

            try {
                failureTrackingService.record(command.sourceEventType(), ex);
            } catch (RuntimeException trackingException) {
                log.error(
                        "Could not persist notification failure: eventType={}, exceptionType={}",
                        command.sourceEventType(),
                        trackingException.getClass().getSimpleName()
                );
            }
        }
    }
}
