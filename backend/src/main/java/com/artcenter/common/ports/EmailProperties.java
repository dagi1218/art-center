package com.artcenter.common.ports;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Externalized sender metadata for outbound email delivery (ART-107).
 */
@Component
public class EmailProperties {

    private final String provider;
    private final String fromAddress;
    private final String fromName;
    private final String replyTo;

    public EmailProperties(
            @Value("${artcenter.mail.provider:smtp}") String provider,
            @Value("${artcenter.mail.from-address:no-reply@artcenter.local}") String fromAddress,
            @Value("${artcenter.mail.from-name:ArtCenter}") String fromName,
            @Value("${artcenter.mail.reply-to:}") String replyTo
    ) {
        this.provider = provider;
        this.fromAddress = fromAddress;
        this.fromName = fromName;
        this.replyTo = replyTo;
    }

    public String getProvider() {
        return provider;
    }

    public String getFromAddress() {
        return fromAddress;
    }

    public String getFromName() {
        return fromName;
    }

    public String getReplyTo() {
        return replyTo;
    }
}
