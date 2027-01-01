package com.artcenter.communication.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.api.NotificationItemResponse;
import com.artcenter.communication.api.NotificationPageResponse;
import com.artcenter.communication.domain.Notification;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.infrastructure.NotificationRepository;
import com.artcenter.communication.infrastructure.NotificationPreferenceRepository;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Manages owner-scoped persistent notification inbox listing, filtering, read/archive state,
 * and permitted soft-deletion (ART-95, FR-NOT-004).
 */
@Service
@Transactional
public class NotificationInboxService {

    private static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final CurrentUserPort currentUserPort;

    public NotificationInboxService(
            NotificationRepository notificationRepository,
            NotificationPreferenceRepository preferenceRepository,
            CurrentUserPort currentUserPort
    ) {
        this.notificationRepository = notificationRepository;
        this.preferenceRepository = preferenceRepository;
        this.currentUserPort = currentUserPort;
    }

    @Transactional(readOnly = true)
    public NotificationPageResponse getInbox(
            Boolean read,
            String categoryParam,
            boolean archived,
            int page,
            int size
    ) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        NotificationCategory category = parseCategory(categoryParam);

        int safePage = Math.max(0, page);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        List<NotificationCategory> hiddenCategories = hiddenInAppCategories(user.id());

        Specification<Notification> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("recipientId"), user.id()));
            predicates.add(cb.isNull(root.get("deletedAt")));
            predicates.add(cb.equal(root.get("archived"), archived));
            if (!hiddenCategories.isEmpty()) {
                predicates.add(cb.or(
                        cb.not(root.get("category").in(hiddenCategories)),
                        cb.isTrue(root.get("mandatory"))
                ));
            }
            if (read != null) {
                predicates.add(cb.equal(root.get("read"), read));
            }
            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        PageRequest pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        Page<Notification> result = notificationRepository.findAll(spec, pageable);
        long unreadCount = notificationRepository.count((root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("recipientId"), user.id()));
            predicates.add(cb.isNull(root.get("deletedAt")));
            predicates.add(cb.isFalse(root.get("archived")));
            predicates.add(cb.isFalse(root.get("read")));
            if (!hiddenCategories.isEmpty()) {
                predicates.add(cb.or(
                        cb.not(root.get("category").in(hiddenCategories)),
                        cb.isTrue(root.get("mandatory"))
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        });

        List<NotificationItemResponse> items = result.getContent()
                .stream()
                .map(NotificationItemResponse::from)
                .toList();

        return new NotificationPageResponse(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                unreadCount
        );
    }

    public NotificationItemResponse markRead(UUID notificationId) {
        Notification notification = requireOwnedNotification(notificationId);
        notification.markRead(Instant.now());
        Notification saved = notificationRepository.save(notification);
        return NotificationItemResponse.from(saved);
    }

    public NotificationItemResponse archive(UUID notificationId) {
        Notification notification = requireOwnedNotification(notificationId);
        notification.archive();
        Notification saved = notificationRepository.save(notification);
        return NotificationItemResponse.from(saved);
    }

    public NotificationItemResponse unarchive(UUID notificationId) {
        Notification notification = requireOwnedNotification(notificationId);
        notification.unarchive();
        Notification saved = notificationRepository.save(notification);
        return NotificationItemResponse.from(saved);
    }

    public void deleteNotification(UUID notificationId) {
        Notification notification = requireOwnedNotification(notificationId);
        if (!notification.isRead() && notification.getCategory().isEssential()) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ESSENTIAL_NOTIFICATION_MUST_BE_READ",
                    "Read essential security, moderation, or transaction notifications before removing them."
            );
        }
        notification.softDelete(Instant.now());
        notificationRepository.save(notification);
    }

    private Notification requireOwnedNotification(UUID notificationId) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        Notification notification = notificationRepository.findById(notificationId)
                .filter(n -> !n.isDeleted())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "NOTIFICATION_NOT_FOUND",
                        "Notification was not found."
                ));

        if (!notification.getRecipientId().equals(user.id())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "NOTIFICATION_FORBIDDEN",
                    "You do not have permission to access or modify another user's notification."
            );
        }
        if (!notification.isMandatory() && !notification.getCategory().isEssential()
                && preferenceRepository.findByRecipientIdAndCategory(user.id(), notification.getCategory())
                .filter(preference -> !preference.isInAppEnabled())
                .isPresent()) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    "NOTIFICATION_NOT_FOUND",
                    "Notification was not found."
            );
        }
        return notification;
    }

    private List<NotificationCategory> hiddenInAppCategories(UUID recipientId) {
        return preferenceRepository.findAllByRecipientIdAndInAppEnabledFalse(recipientId)
                .stream()
                .map(preference -> preference.getCategory())
                .filter(category -> !category.isEssential())
                .toList();
    }

    private NotificationCategory parseCategory(String rawCategory) {
        if (rawCategory == null || rawCategory.isBlank()) {
            return null;
        }
        try {
            return NotificationCategory.valueOf(rawCategory.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_NOTIFICATION_CATEGORY",
                    "Unsupported notification category filter."
            );
        }
    }
}
