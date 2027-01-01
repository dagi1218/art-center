package com.artcenter.communication.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.api.NotificationPreferenceItemResponse;
import com.artcenter.communication.api.NotificationPreferenceUpdate;
import com.artcenter.communication.api.NotificationPreferencesRequest;
import com.artcenter.communication.api.NotificationPreferencesResponse;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.domain.NotificationPreference;
import com.artcenter.communication.infrastructure.NotificationPreferenceRepository;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class NotificationPreferencesService {

    private final NotificationPreferenceRepository preferenceRepository;
    private final CurrentUserPort currentUserPort;

    public NotificationPreferencesService(
            NotificationPreferenceRepository preferenceRepository,
            CurrentUserPort currentUserPort
    ) {
        this.preferenceRepository = preferenceRepository;
        this.currentUserPort = currentUserPort;
    }

    @Transactional(readOnly = true)
    public NotificationPreferencesResponse getPreferences() {
        UUID recipientId = currentUserPort.requireCurrentUser().id();
        Map<NotificationCategory, NotificationPreference> saved = new EnumMap<>(NotificationCategory.class);
        preferenceRepository.findAllByRecipientIdOrderByCategoryAsc(recipientId)
                .forEach(preference -> saved.put(preference.getCategory(), preference));

        List<NotificationPreferenceItemResponse> categories = new ArrayList<>();
        for (NotificationCategory category : NotificationCategory.values()) {
            NotificationPreference preference = saved.get(category);
            categories.add(preference == null
                    ? NotificationPreferenceItemResponse.defaults(category)
                    : NotificationPreferenceItemResponse.from(preference));
        }
        return new NotificationPreferencesResponse(categories);
    }

    public NotificationPreferencesResponse updatePreferences(NotificationPreferencesRequest request) {
        if (request == null || request.categories() == null || request.categories().isEmpty()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "NOTIFICATION_PREFERENCES_REQUIRED",
                    "At least one notification category preference is required."
            );
        }

        UUID recipientId = currentUserPort.requireCurrentUser().id();
        Map<NotificationCategory, Boolean> seen = new EnumMap<>(NotificationCategory.class);
        for (NotificationPreferenceUpdate update : request.categories()) {
            if (update.category() == null || update.inAppEnabled() == null || update.emailEnabled() == null
                    || update.smsEnabled() == null || update.pushEnabled() == null
                    || seen.putIfAbsent(update.category(), Boolean.TRUE) != null) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_NOTIFICATION_PREFERENCES",
                        "Each notification category must appear once with both channel settings."
                );
            }

            NotificationPreference preference = preferenceRepository
                    .findByRecipientIdAndCategory(recipientId, update.category())
                    .orElseGet(() -> new NotificationPreference(recipientId, update.category()));
            preference.update(update.inAppEnabled(), update.emailEnabled(), update.smsEnabled(), update.pushEnabled());
            preferenceRepository.save(preference);
        }

        return getPreferences();
    }
}
