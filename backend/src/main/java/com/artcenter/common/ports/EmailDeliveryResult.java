package com.artcenter.common.ports;

/**
 * Secret-safe outcome returned by {@link EmailSenderPort#deliver(EmailMessage)} (ART-107).
 */
public record EmailDeliveryResult(
        boolean delivered,
        String provider,
        String failureCode,
        String safeErrorMessage
) {
    public static EmailDeliveryResult success(String provider) {
        return new EmailDeliveryResult(true, provider, null, null);
    }

    public static EmailDeliveryResult failure(String provider, String failureCode, String safeErrorMessage) {
        return new EmailDeliveryResult(false, provider, failureCode, safeErrorMessage);
    }
}
