package com.artcenter.trust.infrastructure;

import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.communication.infrastructure.MessageRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.trust.application.ReportTargetValidator;
import com.artcenter.trust.domain.ReportTargetType;
import com.artcenter.trust.infrastructure.TransactionReviewRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class JpaReportTargetValidator implements ReportTargetValidator {

    private final ArtworkRepository artworkRepository;
    private final AuctionRepository auctionRepository;
    private final MessageRepository messageRepository;
    private final UserAccountRepository userAccountRepository;
    private final TransactionReviewRepository transactionReviewRepository;

    public JpaReportTargetValidator(
            ArtworkRepository artworkRepository,
            AuctionRepository auctionRepository,
            MessageRepository messageRepository,
            UserAccountRepository userAccountRepository,
            TransactionReviewRepository transactionReviewRepository
    ) {
        this.artworkRepository = artworkRepository;
        this.auctionRepository = auctionRepository;
        this.messageRepository = messageRepository;
        this.userAccountRepository = userAccountRepository;
        this.transactionReviewRepository = transactionReviewRepository;
    }

    @Override
    public boolean exists(ReportTargetType targetType, UUID targetId) {
        if (targetType == null || targetId == null) {
            return false;
        }

        return switch (targetType) {
            case PROFILE -> userAccountRepository.existsById(targetId);
            case ARTWORK -> artworkRepository.existsById(targetId);
            case AUCTION -> auctionRepository.existsById(targetId);
            case MESSAGE -> messageRepository.existsById(targetId);

            // These target types do not have implemented repositories yet.
            // Fail closed until their validation is implemented.
            case REVIEW -> transactionReviewRepository.existsById(targetId);
            case EXHIBITION, COMMERCIAL_BEHAVIOR -> false;
        };
    }
}
