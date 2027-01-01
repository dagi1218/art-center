package com.artcenter.common.ports;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Local/console SMS adapter for development without live SMS provider credentials.
 * OTP codes are printed only for the local console provider so developers can complete ART-15.
 */
@Component
@ConditionalOnProperty(name = "artcenter.sms.provider", havingValue = "console", matchIfMissing = true)
public class ConsoleSmsSenderAdapter implements SmsSenderPort {

    private static final Logger log = LoggerFactory.getLogger(ConsoleSmsSenderAdapter.class);

    @Override
    public void sendOtp(String phoneNumber, String otpCode) {
        String masked = phoneNumber.length() > 4
                ? "***" + phoneNumber.substring(phoneNumber.length() - 4)
                : "***";
        log.info("[DEV SMS OTP] target={} code={}", masked, otpCode);
    }
}
