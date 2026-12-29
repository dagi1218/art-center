package com.artcenter.trust.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.AuctionModerationPort;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.communication.domain.Message;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.infrastructure.MessageRepository;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.domain.AccountLifecycleEvent;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.AccountLifecycleEventRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.trust.api.ModerationAppealResponse;
import com.artcenter.trust.api.AppealableEnforcementResponse;
import com.artcenter.trust.domain.ModerationAction;
import com.artcenter.trust.domain.ModerationAppeal;
import com.artcenter.trust.domain.ModerationAppealStatus;
import com.artcenter.trust.domain.ModerationEnforcement;
import com.artcenter.trust.domain.ReportTargetType;
import com.artcenter.trust.domain.TransactionReview;
import com.artcenter.trust.infrastructure.ModerationAppealRepository;
import com.artcenter.trust.infrastructure.ModerationEnforcementRepository;
import com.artcenter.trust.infrastructure.TransactionReviewRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ModerationAppealService {

    private final ModerationAppealRepository appealRepository;
    private final ModerationEnforcementRepository enforcementRepository;
    private final CurrentUserPort currentUserPort;
    private final ArtworkRepository artworkRepository;
    private final MessageRepository messageRepository;
    private final TransactionReviewRepository reviewRepository;
    private final AuctionRepository auctionRepository;
    private final UserAccountRepository userAccountRepository;
    private final AccountLifecycleEventRepository accountLifecycleEventRepository;
    private final AuctionModerationPort auctionModerationPort;
    private final AuditTrailPort auditTrailPort;
    private final ApplicationEventPublisher eventPublisher;

    public ModerationAppealService(
            ModerationAppealRepository appealRepository,
            ModerationEnforcementRepository enforcementRepository,
            CurrentUserPort currentUserPort,
            ArtworkRepository artworkRepository,
            MessageRepository messageRepository,
            TransactionReviewRepository reviewRepository,
            AuctionRepository auctionRepository,
            UserAccountRepository userAccountRepository,
            AccountLifecycleEventRepository accountLifecycleEventRepository,
            AuctionModerationPort auctionModerationPort,
            AuditTrailPort auditTrailPort,
            ApplicationEventPublisher eventPublisher
    ) {
        this.appealRepository = appealRepository;
        this.enforcementRepository = enforcementRepository;
        this.currentUserPort = currentUserPort;
        this.artworkRepository = artworkRepository;
        this.messageRepository = messageRepository;
        this.reviewRepository = reviewRepository;
        this.auctionRepository = auctionRepository;
        this.userAccountRepository = userAccountRepository;
        this.accountLifecycleEventRepository = accountLifecycleEventRepository;
        this.auctionModerationPort = auctionModerationPort;
        this.auditTrailPort = auditTrailPort;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public ModerationAppealResponse submit(UUID enforcementId, String explanation) {
        AuthenticatedUserSummary appellant = currentUserPort.requireCurrentUser();
        if (explanation == null || explanation.isBlank() || explanation.trim().length() > 2000) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_APPEAL_EXPLANATION",
                    "An appeal explanation between 1 and 2000 characters is required.");
        }
        ModerationEnforcement enforcement = findEnforcement(enforcementId);
        UUID affectedUserId = resolveAffectedUser(enforcement);
        if (!appellant.id().equals(affectedUserId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "MODERATION_APPEAL_FORBIDDEN",
                    "Only the user affected by this enforcement may appeal it.");
        }
        if (appealRepository.existsByEnforcementIdAndAppellantIdAndStatus(
                enforcementId, appellant.id(), ModerationAppealStatus.PENDING)) {
            throw new DomainException(HttpStatus.CONFLICT, "PENDING_APPEAL_EXISTS",
                    "An appeal for this enforcement is already pending.");
        }

        ModerationAppeal appeal = appealRepository.save(
                new ModerationAppeal(enforcementId, appellant.id(), explanation));
        auditTrailPort.record(appellant.id(), "MODERATION_APPEAL_SUBMITTED", "MODERATION_ENFORCEMENT",
                enforcementId.toString(), null, ModerationAppealStatus.PENDING.name(), "Appeal submitted.");
        eventPublisher.publishEvent(new PlatformNotificationEvent(
                NotificationCategory.MODERATION, appellant.id(), "Moderation appeal submitted",
                "Your appeal has been received and is pending review.",
                "MODERATION_APPEAL_SUBMITTED", appeal.getId().toString(), Instant.now()));
        return ModerationAppealResponse.from(appeal, enforcement);
    }

    @Transactional(readOnly = true)
    public List<ModerationAppealResponse> getMyAppeals() {
        UUID appellantId = currentUserPort.requireCurrentUser().id();
        return appealRepository.findAllByAppellantIdOrderBySubmittedAtDesc(appellantId)
            .stream().map(appeal -> ModerationAppealResponse.from(
                appeal, findEnforcement(appeal.getEnforcementId()))).toList();
    }

    @Transactional(readOnly = true)
    public List<AppealableEnforcementResponse> getAppealableEnforcements() {
        UUID appellantId = currentUserPort.requireCurrentUser().id();
        return enforcementRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(enforcement -> {
                    try {
                        return appellantId.equals(resolveAffectedUser(enforcement))
                            && !appealRepository.existsByEnforcementIdAndAppellantId(
                                enforcement.getId(), appellantId);
                    } catch (DomainException ignored) {
                        return false;
                    }
                })
                .map(AppealableEnforcementResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ModerationAppealResponse> getQueue(ModerationAppealStatus status) {
        requireAdmin();
        List<ModerationAppeal> appeals = status == null
                ? appealRepository.findAllByStatusOrderBySubmittedAtAsc(ModerationAppealStatus.PENDING)
                : appealRepository.findAllByStatusOrderBySubmittedAtAsc(status);
        return appeals.stream().map(appeal -> ModerationAppealResponse.from(
            appeal, findEnforcement(appeal.getEnforcementId()))).toList();
    }

    @Transactional(readOnly = true)
    public ModerationAppealResponse getForReview(UUID appealId) {
        requireAdmin();
        ModerationAppeal appeal = findAppeal(appealId);
        return ModerationAppealResponse.from(appeal, findEnforcement(appeal.getEnforcementId()));
    }

    @Transactional
    public ModerationAppealResponse decide(UUID appealId, ModerationAppealStatus outcome, String reason) {
        AuthenticatedUserSummary reviewer = requireAdmin();
        if (outcome == null || outcome == ModerationAppealStatus.PENDING) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_APPEAL_OUTCOME",
                    "Appeal outcome must be UPHELD or OVERTURNED.");
        }
        if (reason == null || reason.isBlank() || reason.trim().length() > 1000) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_APPEAL_REASON",
                    "A review reason between 1 and 1000 characters is required.");
        }
        ModerationAppeal appeal = appealRepository.findByIdForUpdate(appealId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "MODERATION_APPEAL_NOT_FOUND",
                        "The moderation appeal was not found."));
        if (appeal.getStatus() != ModerationAppealStatus.PENDING) {
            throw new DomainException(HttpStatus.CONFLICT, "MODERATION_APPEAL_ALREADY_DECIDED",
                    "Only pending appeals can be decided.");
        }
        ModerationEnforcement enforcement = findEnforcement(appeal.getEnforcementId());
        if (outcome == ModerationAppealStatus.OVERTURNED) {
            try {
                restoreEnforcement(enforcement, appeal.getId(), reviewer.id());
            } catch (IllegalStateException exception) {
                throw restorationConflict();
            }
        }
        appeal.decide(reviewer.id(), outcome, reason);
        ModerationAppeal saved = appealRepository.save(appeal);
        auditTrailPort.record(reviewer.id(), "MODERATION_APPEAL_" + outcome.name(),
                "MODERATION_APPEAL", saved.getId().toString(), ModerationAppealStatus.PENDING.name(),
                outcome.name(), reason.trim());
        eventPublisher.publishEvent(new PlatformNotificationEvent(
                NotificationCategory.MODERATION, saved.getAppellantId(),
                outcome == ModerationAppealStatus.OVERTURNED ? "Moderation appeal approved" : "Moderation appeal denied",
                (outcome == ModerationAppealStatus.OVERTURNED
                        ? "Your appeal was approved; the original enforcement was overturned. Reviewer reason: "
                        : "The original enforcement decision was upheld. Reviewer reason: ") + reason.trim(),
                "MODERATION_APPEAL_" + outcome.name(), saved.getId().toString(), Instant.now()));
        return ModerationAppealResponse.from(saved, enforcement);
    }

    private void restoreEnforcement(ModerationEnforcement enforcement, UUID appealId, UUID reviewerId) {
        ModerationAction action;
        ReportTargetType targetType;
        try {
            action = ModerationAction.valueOf(enforcement.getAction());
            targetType = ReportTargetType.valueOf(enforcement.getTargetType());
        } catch (IllegalArgumentException exception) {
            throw restorationConflict();
        }
        UUID targetId = enforcement.getTargetId();
        if (enforcementRepository.existsByTargetTypeAndTargetIdAndCreatedAtAfter(
                enforcement.getTargetType(), targetId, enforcement.getCreatedAt())) {
            throw restorationConflict();
        }
        switch (action) {
            case RESTRICT_ARTWORK -> {
                if (targetType != ReportTargetType.ARTWORK) throw restorationConflict();
                var artwork = artworkRepository.findByIdForUpdate(targetId).orElseThrow(() -> restorationConflict());
                artwork.restoreAfterModerationAppeal();
                artworkRepository.save(artwork);
            }
            case HIDE_MESSAGE -> {
                if (targetType != ReportTargetType.MESSAGE) throw restorationConflict();
                Message message = messageRepository.findByIdForUpdate(targetId).orElseThrow(() -> restorationConflict());
                message.restoreAfterModerationAppeal();
                messageRepository.save(message);
            }
            case HIDE_REVIEW -> {
                if (targetType != ReportTargetType.REVIEW) throw restorationConflict();
                TransactionReview review = reviewRepository.findByIdForUpdate(targetId).orElseThrow(() -> restorationConflict());
                if (!review.restoreAfterModerationAppeal()) throw restorationConflict();
                reviewRepository.save(review);
            }
            case SUSPEND_ACCOUNT -> {
                if (targetType != ReportTargetType.PROFILE) throw restorationConflict();
                UserAccount account = userAccountRepository.findById(targetId).orElseThrow(() -> restorationConflict());
                if (!account.isModerationSuspended()) throw restorationConflict();
                account.reinstate();
                userAccountRepository.save(account);
                accountLifecycleEventRepository.save(new AccountLifecycleEvent(
                        UUID.randomUUID(), targetId, "SUSPENDED", account.getAccountStatus(), reviewerId,
                        "Moderation suspension overturned by appeal " + appealId + "."));
            }
            case CANCEL_AUCTION -> {
                if (targetType != ReportTargetType.AUCTION) throw restorationConflict();
                auctionModerationPort.restoreAuctionAfterAppeal(targetId, enforcement.getId(), reviewerId);
            }
            case NO_ACTION -> throw restorationConflict();
        }
    }

    private UUID resolveAffectedUser(ModerationEnforcement enforcement) {
        ModerationAction action;
        ReportTargetType targetType;
        try {
            action = ModerationAction.valueOf(enforcement.getAction());
            targetType = ReportTargetType.valueOf(enforcement.getTargetType());
        } catch (IllegalArgumentException exception) {
            throw new DomainException(HttpStatus.CONFLICT, "MODERATION_APPEAL_NOT_ELIGIBLE",
                    "This enforcement is not eligible for appeal.");
        }
        UUID targetId = enforcement.getTargetId();
        if (action == ModerationAction.SUSPEND_ACCOUNT && targetType == ReportTargetType.PROFILE) return targetId;
        if (action == ModerationAction.RESTRICT_ARTWORK && targetType == ReportTargetType.ARTWORK)
            return artworkRepository.findById(targetId).map(a -> a.getArtistId()).orElseThrow(this::enforcementNotFound);
        if (action == ModerationAction.HIDE_MESSAGE && targetType == ReportTargetType.MESSAGE)
            return messageRepository.findById(targetId).map(Message::getSenderId).orElseThrow(this::enforcementNotFound);
        if (action == ModerationAction.HIDE_REVIEW && targetType == ReportTargetType.REVIEW)
            return reviewRepository.findById(targetId).map(TransactionReview::getReviewerId).orElseThrow(this::enforcementNotFound);
        if (action == ModerationAction.CANCEL_AUCTION && targetType == ReportTargetType.AUCTION)
            return auctionRepository.findById(targetId).map(a -> a.getArtistId()).orElseThrow(this::enforcementNotFound);
        throw new DomainException(HttpStatus.CONFLICT, "MODERATION_APPEAL_NOT_ELIGIBLE",
                "This enforcement is not eligible for appeal.");
    }

    private ModerationEnforcement findEnforcement(UUID id) {
        if (id == null) throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_ENFORCEMENT_ID",
                "A valid enforcement ID is required.");
        return enforcementRepository.findById(id).orElseThrow(this::enforcementNotFound);
    }

    private ModerationAppeal findAppeal(UUID id) {
        if (id == null) throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_APPEAL_ID",
                "A valid appeal ID is required.");
        return appealRepository.findById(id).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "MODERATION_APPEAL_NOT_FOUND", "The moderation appeal was not found."));
    }

    private DomainException enforcementNotFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "MODERATION_ENFORCEMENT_NOT_FOUND",
                "The moderation enforcement was not found.");
    }

    private DomainException restorationConflict() {
        return new DomainException(HttpStatus.CONFLICT, "MODERATION_ENFORCEMENT_NOT_RESTORABLE",
                "The enforcement can no longer be safely reversed; the appeal remains pending.");
    }

    private AuthenticatedUserSummary requireAdmin() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.hasRole("ADMIN")) {
            throw new DomainException(HttpStatus.FORBIDDEN, "MODERATION_APPEAL_REVIEW_FORBIDDEN",
                    "Only authorized reviewers may access or decide moderation appeals.");
        }
        return user;
    }
}
