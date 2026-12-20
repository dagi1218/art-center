package com.artcenter.common.ports;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Live SMS adapter for AfroMessage. Failures propagate so verification is never bypassed.
 */
@Component
@ConditionalOnProperty(name = "artcenter.sms.provider", havingValue = "afromessage")
public class AfroMessageSmsSenderAdapter implements SmsSenderPort {

    private final RestClient restClient;
    private final String apiKey;
    private final String senderId;

    public AfroMessageSmsSenderAdapter(
            @Value("${artcenter.sms.afromessage.base-url:https://api.afromessage.com}") String baseUrl,
            @Value("${artcenter.sms.afromessage.api-key:}") String apiKey,
            @Value("${artcenter.sms.afromessage.sender-id:ArtCenter}") String senderId
    ) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.apiKey = apiKey;
        this.senderId = senderId;
    }

    @Override
    public void sendOtp(String phoneNumber, String otpCode) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("AfroMessage API key is not configured.");
        }
        restClient.post()
                .uri("/api/send")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + apiKey)
                .body(Map.of(
                        "from", senderId,
                        "sender", senderId,
                        "to", phoneNumber,
                        "message", "Your ArtCenter verification code is " + otpCode
                ))
                .retrieve()
                .toBodilessEntity();
    }
}
