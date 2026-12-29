package com.artcenter.communication.infrastructure;

import com.artcenter.communication.application.NotificationGenerationFailureQueryPort;
import com.artcenter.communication.domain.NotificationGenerationFailure;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class NotificationGenerationFailureQueryAdapter implements NotificationGenerationFailureQueryPort {

    private final NotificationGenerationFailureRepository repository;

    public NotificationGenerationFailureQueryAdapter(NotificationGenerationFailureRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<NotificationGenerationFailure> findTop100Recent() {
        return repository.findTop100ByOrderByFailedAtDesc();
    }
}
