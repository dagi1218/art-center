
package com.artcenter.common.email.application;

import com.artcenter.common.config.CorrelationIdFilter;
import com.artcenter.common.email.domain.EmailDeliveryAttempt;
import com.artcenter.common.email.infrastructure.EmailDeliveryAttemptRepository;
import com.artcenter.common.ports.EmailDeliveryResult;
import com.artcenter.common.ports.EmailMessage;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class EmailDeliveryTrackingService {

    private final EmailDeliveryAttemptRepository repository;

    public EmailDeliveryTrackingService(
            EmailDeliveryAttemptRepository repository
    ) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(EmailMessage message, EmailDeliveryResult result) {

        String category = message.category() != null
                ? message.category().name()
                : "NOTIFICATION";

        String provider = result != null && result.provider() != null
                ? result.provider()
                : "unknown";

        boolean delivered = result != null && result.delivered();

        String failureCode = delivered
                ? null
                : result != null && result.failureCode() != null
                    ? result.failureCode()
                    : "EMAIL_DELIVERY_FAILED";

        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);

        EmailDeliveryAttempt attempt = new EmailDeliveryAttempt(
                UUID.randomUUID(),
                category,
                provider,
                delivered,
                failureCode,
                correlationId,
                Instant.now()
        );

        repository.save(attempt);
    }
}
