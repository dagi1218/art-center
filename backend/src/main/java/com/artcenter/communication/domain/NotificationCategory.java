package com.artcenter.communication.domain;

/**
 * Supported notification categories aligned with FR-NOT-001 and FR-NOT-003 (ART-92).
 */
public enum NotificationCategory {
    MESSAGES(false),
    TRANSACTIONS(true),
    AUCTIONS(false),
    EXHIBITIONS(false),
    FOLLOWED_ACCOUNTS(false),
    MODERATION(true),
    SECURITY(true);

    private final boolean essential;

    NotificationCategory(boolean essential) {
        this.essential = essential;
    }

    /**
     * Essential categories cannot be suppressed completely by optional user preferences.
     */
    public boolean isEssential() {
        return essential;
    }
}
