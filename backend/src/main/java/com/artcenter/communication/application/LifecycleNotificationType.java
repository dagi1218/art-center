package com.artcenter.communication.application;

import com.artcenter.communication.domain.NotificationCategory;

public enum LifecycleNotificationType {
    AUCTION_CREATED(NotificationCategory.AUCTIONS, "Auction scheduled", "Your auction listing was created.", false),
    AUCTION_SCHEDULED(NotificationCategory.AUCTIONS, "Auction scheduled", "Your auction is scheduled to begin.", false),
    AUCTION_OPENED(NotificationCategory.AUCTIONS, "Auction is open", "Bidding is now open for your auction.", false),
    AUCTION_CLOSING_SOON(NotificationCategory.AUCTIONS, "Auction closing soon", "An auction you bid on closes in {leadTime}.", false),
    AUCTION_CLOSED(NotificationCategory.AUCTIONS, "Auction closed", "An auction you participated in has closed.", false),
    AUCTION_WINNER(NotificationCategory.AUCTIONS, "You won the auction", "Your bid won the auction. Complete payment by the stated deadline.", true),
    AUCTION_OUTBID(NotificationCategory.AUCTIONS, "Auction update", "A higher bid was placed. Bidder identities are not shared.", false),
    AUCTION_RESERVE_NOT_MET(NotificationCategory.AUCTIONS, "Auction ended without a sale", "The auction ended without meeting its reserve.", false),
    AUCTION_NO_SALE(NotificationCategory.AUCTIONS, "Auction ended without a sale", "The auction ended without a winning bid.", false),
    BID_SUBMISSION_DEADLINE(NotificationCategory.AUCTIONS, "Bidding deadline approaching", "The bidding deadline for an auction you bid on is in {leadTime}.", false),
    PAYMENT_DEADLINE(NotificationCategory.AUCTIONS, "Payment deadline reminder", "Payment for your winning bid is due soon.", true),

    EXHIBITION_CREATED(NotificationCategory.EXHIBITIONS, "Exhibition scheduled", "An exhibition you are participating in was created.", false),
    EXHIBITION_SCHEDULED(NotificationCategory.EXHIBITIONS, "Exhibition scheduled", "An exhibition you are participating in has been scheduled.", false),
    EXHIBITION_OPENED(NotificationCategory.EXHIBITIONS, "Exhibition is open", "An exhibition you are participating in is now open to the public.", false),
    EXHIBITION_CLOSING_SOON(NotificationCategory.EXHIBITIONS, "Exhibition closing soon", "An exhibition you are interested in is closing soon.", false),
    EXHIBITION_CLOSED(NotificationCategory.EXHIBITIONS, "Exhibition closed", "An exhibition you participated in has closed.", false),
    EXHIBITOR_INVITATION_SENT(NotificationCategory.EXHIBITIONS, "Exhibition invitation", "You have received an invitation to exhibit.", false),
    EXHIBITOR_INVITATION_ACCEPTED(NotificationCategory.EXHIBITIONS, "Invitation accepted", "Your exhibition invitation was accepted.", false),
    EXHIBITOR_INVITATION_DECLINED(NotificationCategory.EXHIBITIONS, "Invitation declined", "Your exhibition invitation was declined.", false),
    APPLICATION_RECEIVED(NotificationCategory.EXHIBITIONS, "Application received", "Your exhibition application was received.", false),
    SELECTION_ACCEPTED(NotificationCategory.EXHIBITIONS, "Application selected", "Your exhibition application was accepted.", false),
    SELECTION_REJECTED(NotificationCategory.EXHIBITIONS, "Application update", "Your exhibition application was not selected.", false),
    SELECTION_WAITLISTED(NotificationCategory.EXHIBITIONS, "Application update", "Your exhibition application was placed on the waitlist.", false),
    VISITOR_INTEREST_REGISTERED(NotificationCategory.EXHIBITIONS, "Interest registered", "You will receive updates about this exhibition.", false),
    VISITOR_UPCOMING_REMINDER(NotificationCategory.EXHIBITIONS, "Exhibition coming soon", "An exhibition you are interested in is coming up.", false),
    EXHIBITION_FEEDBACK_REQUEST(NotificationCategory.EXHIBITIONS, "Share exhibition feedback", "Tell us about your exhibition experience.", false);

    private final NotificationCategory category;
    private final String title;
    private final String body;
    private final boolean mandatory;

    LifecycleNotificationType(
            NotificationCategory category,
            String title,
            String body,
            boolean mandatory
    ) {
        this.category = category;
        this.title = title;
        this.body = body;
        this.mandatory = mandatory;
    }

    public NotificationCategory category() {
        return category;
    }

    public String title() {
        return title;
    }

    public String body() {
        return body;
    }

    public boolean mandatory() {
        return mandatory;
    }

    public String templateVersion() {
        return "1";
    }
}
