package com.artcenter.artwork.domain;

public enum SaleAvailabilityStatus {
    AVAILABLE("Available"),
    RESERVED("Reserved"),
    SOLD("Sold");

    private final String label;

    SaleAvailabilityStatus(String label) { this.label = label; }

    public String label() { return label; }

    public static SaleAvailabilityStatus fromLabel(String value) {
        for (SaleAvailabilityStatus status : values()) {
            if (status.label.equalsIgnoreCase(value)) return status;
        }
        throw new IllegalArgumentException("Unknown sale availability status: " + value);
    }
}
