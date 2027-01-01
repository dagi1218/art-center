
package com.artcenter.sales.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.api.ConversationSummary;
import com.artcenter.communication.application.ConversationService;
import com.artcenter.communication.application.MessageService;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.application.UserLookupPort;
import com.artcenter.sales.api.ArtworkInquiryRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ArtworkInquiryService {

    private final ArtworkRepository artworkRepository;
    private final CurrentUserPort currentUserPort;
    private final UserLookupPort userLookupPort;
    private final ConversationService conversationService;
    private final MessageService messageService;

    public ArtworkInquiryService(
            ArtworkRepository artworkRepository,
            CurrentUserPort currentUserPort,
            UserLookupPort userLookupPort,
            ConversationService conversationService,
            MessageService messageService
    ) {
        this.artworkRepository = artworkRepository;
        this.currentUserPort = currentUserPort;
        this.userLookupPort = userLookupPort;
        this.conversationService = conversationService;
        this.messageService = messageService;
    }

    /**
     * Submits a general or artwork-specific inquiry to an eligible artist.
     *
     * An inquiry creates or reuses a conversation and sends a message.
     * It does not reserve or purchase the artwork.
     */
    @Transactional
    public ConversationSummary submitInquiry(ArtworkInquiryRequest request) {

        // 1. Validate the authenticated buyer.
        AuthenticatedUserSummary buyer = currentUserPort.requireCurrentUser();

        if (!"ACTIVE".equalsIgnoreCase(buyer.accountStatus())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Your account must be active to submit an inquiry."
            );
        }

        if (!buyer.hasRole("BUYER")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "BUYER_ROLE_REQUIRED",
                    "An active buyer role is required to submit an inquiry."
            );
        }

        // 2. Validate the intended artist.
        if (buyer.id().equals(request.artistId())) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "SELF_INQUIRY_NOT_ALLOWED",
                    "You cannot submit an inquiry to yourself."
            );
        }

        if (!userLookupPort.isEligibleArtist(request.artistId())) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    "ARTIST_NOT_FOUND",
                    "The requested artist does not exist or is not eligible to receive inquiries."
            );
        }

        // 3. Validate the artwork only when one was provided.
        if (request.artworkId() != null) {

            Artwork artwork = artworkRepository.findById(request.artworkId())
                    .orElseThrow(() -> new DomainException(
                            HttpStatus.NOT_FOUND,
                            "ARTWORK_NOT_FOUND",
                            "Artwork not found."
                    ));

            if (!request.artistId().equals(artwork.getArtistId())) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "ARTWORK_ARTIST_MISMATCH",
                        "The selected artwork does not belong to the requested artist."
                );
            }

            if (artwork.isModerationRestricted()) {
                throw new DomainException(
                        HttpStatus.FORBIDDEN,
                        "ARTWORK_MODERATION_RESTRICTED",
                        "This artwork is restricted by moderation."
                );
            }

            if (artwork.isAdministrativelyRestricted()) {
                throw new DomainException(
                        HttpStatus.FORBIDDEN,
                        "ARTWORK_ADMINISTRATIVELY_RESTRICTED",
                        "This artwork is restricted by an administrator."
                );
            }

            if (artwork.getLifecycleState() != LifecycleState.PUBLISHED) {
                throw new DomainException(
                        HttpStatus.CONFLICT,
                        "ARTWORK_NOT_PUBLISHED",
                        "Only published artworks can receive artwork-specific inquiries."
                );
            }

            if (artwork.getVisibility() == Visibility.PRIVATE) {
                throw new DomainException(
                        HttpStatus.FORBIDDEN,
                        "ARTWORK_NOT_VISIBLE",
                        "This artwork is not available for public inquiries."
                );
            }

            /*
             * ART-118: The Reserved-artwork inquiry policy is unresolved.
             * Do not hard-code a Reserved-specific rejection until the team
             * confirms whether inquiries remain allowed with a warning or
             * should return HTTP 409.
             *
             * This inquiry does not change commercial status or reserve the artwork.
             */
        }

        // 4. Create or reuse a conversation with the requested artist.
        ConversationSummary conversation = conversationService.startConversation(
                buyer.id(),
                request.artistId(),
                request.artworkId()
        );

        // 5. Send the inquiry as a message.
        messageService.sendMessage(
                conversation.id(),
                buyer.id(),
                request.message()
        );

        // 6. Return the latest summary, verifying the buyer is a participant.
        return conversationService.getConversationSummary(
                conversation.id(),
                buyer.id()
        );
    }
}
