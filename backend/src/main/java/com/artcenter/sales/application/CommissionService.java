package com.artcenter.sales.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.artcenter.sales.api.CommissionResponse;
import com.artcenter.sales.api.CreateCommissionRequest;
import com.artcenter.sales.api.UpdateCommissionRequest;
import com.artcenter.sales.domain.CommissionHistory;
import com.artcenter.sales.domain.CommissionRequest;
import com.artcenter.sales.domain.CommissionStatus;
import com.artcenter.sales.infrastructure.CommissionHistoryRepository;
import com.artcenter.sales.infrastructure.CommissionRequestRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
@Transactional
public class CommissionService {

    private final CommissionRequestRepository commissionRepository;
    private final CommissionHistoryRepository historyRepository;
    private final CurrentUserPort currentUserPort;
    private final ArtistApplicationRepository applicationRepository;
    private final UserRoleRepository userRoleRepository;
    private final ArtistProfileRepository artistProfileRepository;
    private final AuditTrailPort auditTrailPort;
    private final ApplicationEventPublisher eventPublisher;

    public CommissionService(
            CommissionRequestRepository commissionRepository,
            CommissionHistoryRepository historyRepository,
            CurrentUserPort currentUserPort,
            ArtistApplicationRepository applicationRepository,
            UserRoleRepository userRoleRepository,
            ArtistProfileRepository artistProfileRepository,
            AuditTrailPort auditTrailPort,
            ApplicationEventPublisher eventPublisher
    ) {
        this.commissionRepository = commissionRepository;
        this.historyRepository = historyRepository;
        this.currentUserPort = currentUserPort;
        this.applicationRepository = applicationRepository;
        this.userRoleRepository = userRoleRepository;
        this.artistProfileRepository = artistProfileRepository;
        this.auditTrailPort = auditTrailPort;
        this.eventPublisher = eventPublisher;
    }

    public CommissionResponse createCommission(CreateCommissionRequest request) {
        UUID buyerId = currentUserPort.requireCurrentUser().id();
        UUID artistId = request.artistId();

        if (buyerId.equals(artistId)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "COMMISSION_SELF_REQUEST",
                    "You cannot submit a commission request to yourself."
            );
        }

        validateArtistEligibility(artistId);

        CommissionRequest commission = CommissionRequest.create(
                UUID.randomUUID(),
                buyerId,
                artistId,
                request.brief().trim(),
                request.budgetEtb(),
                request.targetDate()
        );

        CommissionRequest saved = commissionRepository.save(commission);

        recordHistory(saved, buyerId, "CREATED", null,
                saved.getStatus(), request.brief());

        auditTrailPort.record(
                buyerId, "COMMISSION_CREATED", "COMMISSION",
                saved.getId().toString(), null,
                saved.getStatus().name(), null
        );

        publishNotification(
                artistId,
                "New commission request",
                "You have received a new commission request.",
                "COMMISSION_CREATED",
                saved.getId()
        );

        return CommissionResponse.from(saved);
    }

    public CommissionResponse updateCommission(
            UUID commissionId,
            UpdateCommissionRequest request
    ) {
        UUID actorId = currentUserPort.requireCurrentUser().id();

        CommissionRequest commission = commissionRepository.findById(commissionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "COMMISSION_NOT_FOUND",
                        "Commission request was not found."
                ));

        CommissionStatus previousStatus = commission.getStatus();
        String eventType;
        String note = null;

        switch (request.action()) {
            case PROPOSE_TERMS -> {
                requireArtist(commission, actorId);
                requireStatus(commission, CommissionStatus.REQUESTED);

                BigDecimal price = request.proposedPriceEtb();
                if (price == null || price.compareTo(new BigDecimal("100.00")) < 0) {
                    throw new DomainException(
                            HttpStatus.BAD_REQUEST,
                            "COMMISSION_INVALID_PROPOSED_PRICE",
                            "A proposed price of at least ETB 100 is required."
                    );
                }

                commission.proposeTerms(price);
                eventType = "TERMS_PROPOSED";
                note = "Proposed price: ETB " + price;
            }

            case ACCEPT -> {
                requireBuyer(commission, actorId);
                requireStatus(commission, CommissionStatus.PROPOSED);
                commission.acceptTerms();
                eventType = "TERMS_ACCEPTED";
                note = "Commission terms accepted.";
            }

            case UPDATE_PROGRESS -> {
                requireArtist(commission, actorId);
                requireStatusOneOf(
                        commission,
                        CommissionStatus.AGREED,
                        CommissionStatus.IN_PROGRESS
                );

                if (request.progressNote() == null
                        || request.progressNote().isBlank()) {
                    throw new DomainException(
                            HttpStatus.BAD_REQUEST,
                            "COMMISSION_PROGRESS_NOTE_REQUIRED",
                            "A progress note is required."
                    );
                }

                note = request.progressNote().trim();
                commission.updateProgress(note);
                eventType = "PROGRESS_UPDATED";
            }

            case REQUEST_CANCELLATION -> {
                requireParticipant(commission, actorId);
                requireStatusOneOf(
                        commission,
                        CommissionStatus.AGREED,
                        CommissionStatus.IN_PROGRESS
                );

                if (request.cancellationReason() == null
                        || request.cancellationReason().isBlank()) {
                    throw new DomainException(
                            HttpStatus.BAD_REQUEST,
                            "COMMISSION_CANCELLATION_REASON_REQUIRED",
                            "A cancellation reason is required."
                    );
                }

                note = request.cancellationReason().trim();
                commission.requestCancellation(actorId, note);
                eventType = "CANCELLATION_REQUESTED";
            }

            case ACCEPT_CANCELLATION -> {
                requireParticipant(commission, actorId);
                requireStatus(commission, CommissionStatus.CANCELLATION_REQUESTED);
                commission.acceptCancellation(actorId);
                eventType = "CANCELLATION_ACCEPTED";
                note = "Cancellation request accepted.";
            }

            case REJECT_CANCELLATION -> {
                requireParticipant(commission, actorId);
                requireStatus(commission, CommissionStatus.CANCELLATION_REQUESTED);
                commission.rejectCancellation(actorId);
                eventType = "CANCELLATION_REJECTED";
                note = "Cancellation request rejected.";
            }

            case MARK_COMPLETED -> {
                requireArtist(commission, actorId);
                commission.markAwaitingBuyerConfirmation();
                eventType = "WORK_SUBMITTED_FOR_COMPLETION";
                note = "Artist marked the work as finished; buyer confirmation is pending.";
            }

            case CONFIRM_COMPLETION -> {
                requireBuyer(commission, actorId);
                commission.confirmCompletion();
                eventType = "COMPLETION_CONFIRMED";
                note = "Buyer confirmed completion of the commission.";
            }

            default -> throw invalidTransition();
        }

        CommissionRequest saved = commissionRepository.save(commission);

        recordHistory(
                saved, actorId, eventType,
                previousStatus, saved.getStatus(), note
        );

        auditTrailPort.record(
                actorId,
                eventType,
                "COMMISSION",
                saved.getId().toString(),
                previousStatus.name(),
                saved.getStatus().name(),
                note
        );

        UUID recipientId = saved.getBuyerId().equals(actorId)
                ? saved.getArtistId()
                : saved.getBuyerId();

        publishNotification(
                recipientId,
                notificationTitle(eventType),
                notificationBody(eventType),
                eventType,
                saved.getId()
        );

        return CommissionResponse.from(saved);
    }

    public com.artcenter.sales.api.CommissionDetailResponse getCommissionDetails(UUID commissionId) {
        UUID actorId = currentUserPort.requireCurrentUser().id();

        CommissionRequest commission = commissionRepository.findById(commissionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "COMMISSION_NOT_FOUND",
                        "Commission request was not found."
                ));

        requireParticipant(commission, actorId);

        var history = historyRepository
                .findAllByCommissionIdOrderByCreatedAtAscIdAsc(commissionId)
                .stream()
                .map(com.artcenter.sales.api.CommissionHistoryResponse::from)
                .toList();

        return new com.artcenter.sales.api.CommissionDetailResponse(
                CommissionResponse.from(commission),
                history
        );
    }
    private void recordHistory(
            CommissionRequest commission,
            UUID actorId,
            String eventType,
            CommissionStatus previousStatus,
            CommissionStatus newStatus,
            String note
    ) {
        historyRepository.save(new CommissionHistory(
                UUID.randomUUID(),
                commission.getId(),
                actorId,
                eventType,
                previousStatus == null ? null : previousStatus.name(),
                newStatus == null ? null : newStatus.name(),
                note
        ));
    }

    private void publishNotification(
            UUID recipientId,
            String title,
            String body,
            String eventType,
            UUID commissionId
    ) {
        eventPublisher.publishEvent(new PlatformNotificationEvent(
                NotificationCategory.TRANSACTIONS,
                recipientId,
                title,
                body,
                eventType,
                commissionId.toString(),
                Instant.now()
        ));
    }

    private String notificationTitle(String eventType) {
        return switch (eventType) {
            case "TERMS_PROPOSED" -> "Commission terms proposed";
            case "TERMS_ACCEPTED" -> "Commission accepted";
            case "PROGRESS_UPDATED" -> "Commission progress updated";
            case "CANCELLATION_REQUESTED" -> "Cancellation requested";
            case "CANCELLATION_ACCEPTED" -> "Commission cancelled";
            case "CANCELLATION_REJECTED" -> "Cancellation rejected";
            case "WORK_SUBMITTED_FOR_COMPLETION" -> "Work ready for confirmation";
            case "COMPLETION_CONFIRMED" -> "Commission completed";
            default -> "Commission updated";
        };
    }

    private String notificationBody(String eventType) {
        return switch (eventType) {
            case "TERMS_PROPOSED" -> "The artist has proposed commission terms.";
            case "TERMS_ACCEPTED" -> "The buyer has accepted the commission terms.";
            case "PROGRESS_UPDATED" -> "The artist has posted a progress update.";
            case "CANCELLATION_REQUESTED" -> "The other participant has requested cancellation. Your response is required.";
            case "CANCELLATION_ACCEPTED" -> "The cancellation request was accepted.";
            case "CANCELLATION_REJECTED" -> "The cancellation request was rejected.";
            case "WORK_SUBMITTED_FOR_COMPLETION" -> "The artist marked the work as finished. Please confirm completion.";
            case "COMPLETION_CONFIRMED" -> "The buyer confirmed that the commission is complete.";
            default -> "The commission has been updated.";
        };
    }

    private void requireArtist(CommissionRequest commission, UUID userId) {
        if (!commission.getArtistId().equals(userId)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_ARTIST_ONLY",
                    "Only the assigned artist can perform this action."
            );
        }
    }

    private void requireBuyer(CommissionRequest commission, UUID userId) {
        if (!commission.getBuyerId().equals(userId)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_BUYER_ONLY",
                    "Only the requesting buyer can perform this action."
            );
        }
    }

    private void requireParticipant(CommissionRequest commission, UUID userId) {
        if (!commission.getBuyerId().equals(userId)
                && !commission.getArtistId().equals(userId)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_ACCESS_DENIED",
                    "You are not a participant in this commission."
            );
        }
    }

    private void requireStatus(
            CommissionRequest commission,
            CommissionStatus expected
    ) {
        if (commission.getStatus() != expected) {
            throw invalidTransition();
        }
    }

    private void requireStatusOneOf(
            CommissionRequest commission,
            CommissionStatus first,
            CommissionStatus second
    ) {
        if (commission.getStatus() != first
                && commission.getStatus() != second) {
            throw invalidTransition();
        }
    }

    private DomainException invalidTransition() {
        return new DomainException(
                HttpStatus.CONFLICT,
                "COMMISSION_INVALID_TRANSITION",
                "This action is not allowed for the commission's current status."
        );
    }

    private void validateArtistEligibility(UUID artistId) {
        boolean approved = applicationRepository
                .findByApplicantIdAndStatus(artistId, ApplicationStatus.APPROVED)
                .isPresent();

        if (!approved) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_ARTIST_NOT_APPROVED",
                    "The selected artist is not an approved artist."
            );
        }

        boolean activeArtistRole = userRoleRepository
                .findByUserIdAndRoleType(artistId, "ARTIST")
                .map(role -> role.isActive())
                .orElse(false);

        if (!activeArtistRole) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_ARTIST_NOT_ACTIVE",
                    "The selected artist does not have an active artist role."
            );
        }

        boolean acceptingCommissions = artistProfileRepository
                .findById(artistId)
                .map(profile -> profile.isOpenForCommissions())
                .orElse(false);

        if (!acceptingCommissions) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ARTIST_NOT_ACCEPTING_COMMISSIONS",
                    "The selected artist is not currently accepting commissions."
            );
        }
    }
}
