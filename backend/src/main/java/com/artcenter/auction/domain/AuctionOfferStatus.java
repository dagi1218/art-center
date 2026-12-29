package com.artcenter.auction.domain;

public enum AuctionOfferStatus {
    PENDING_RESPONSE,
    AWAITING_PAYMENT_REPORT,
    PAYMENT_REPORTED,
    RESPONSE_DEADLINE_MISSED,
    PAYMENT_DEADLINE_MISSED,
    DECLINED,
    FAILED,
    CANCELLED
}