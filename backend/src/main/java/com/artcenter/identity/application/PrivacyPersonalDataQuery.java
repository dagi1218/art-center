package com.artcenter.identity.application;

import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only personal-data lookup and identity-owned cleanup for ART-22 and ART-97.
 * Other modules keep ownership of their tables.
 */
@Component
public class PrivacyPersonalDataQuery {

    private final EntityManager entityManager;
    private final UserRoleRepository userRoleRepository;
    private final ArtistProfileRepository artistProfileRepository;

    public PrivacyPersonalDataQuery(
            EntityManager entityManager,
            UserRoleRepository userRoleRepository,
            ArtistProfileRepository artistProfileRepository
    ) {
        this.entityManager = entityManager;
        this.userRoleRepository = userRoleRepository;
        this.artistProfileRepository = artistProfileRepository;
    }

    public Map<String, Object> snapshot(UserAccount user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("account", accountMap(user));
        data.put("roles", userRoleRepository.findAllByUserId(user.getId()).stream()
                .map(this::roleMap)
                .toList());
        artistProfileRepository.findById(user.getId()).ifPresent(profile -> data.put("artistProfile", artistProfileMap(profile)));
        data.put("artistApplications", rows("""
                SELECT id, display_name, location, primary_medium, status, submitted_at
                FROM artist_applications
                WHERE applicant_id = :userId
                ORDER BY submitted_at DESC
                """, user.getId(), "id", "displayName", "location", "primaryMedium", "status", "submittedAt"));
        data.put("curatorApplications", rows("""
                SELECT id, affiliated_institution, status, submitted_at
                FROM curator_applications
                WHERE applicant_id = :userId
                ORDER BY submitted_at DESC
                """, user.getId(), "id", "affiliatedInstitution", "status", "submittedAt"));
        data.put("notificationPreferences", rows("""
                SELECT category, in_app_enabled, email_enabled
                FROM notification_preferences
                WHERE recipient_id = :userId
                """, user.getId(), "category", "inAppEnabled", "emailEnabled"));
        data.put("recommendationPreferences", rows("""
                SELECT preferred_categories, preferred_mediums
                FROM recommendation_preferences
                WHERE user_id = :userId
                """, user.getId(), "preferredCategories", "preferredMediums"));
        data.put("reviewsWritten", rows("""
                SELECT id, transaction_id, rating, comment, created_at
                FROM transaction_reviews
                WHERE reviewer_id = :userId
                ORDER BY created_at DESC
                """, user.getId(), "id", "transactionId", "rating", "comment", "createdAt"));
        data.put("messagesSent", rows("""
                SELECT id, conversation_id, created_at
                FROM messages
                WHERE sender_id = :userId
                ORDER BY created_at DESC
                """, user.getId(), "id", "conversationId", "createdAt"));
        return data;
    }

    public List<String> retainedRecords(UUID userId) {
        List<String> retained = new ArrayList<>();
        addIfPresent(retained, userId, "account lifecycle history",
                "SELECT COUNT(*) FROM account_lifecycle_events WHERE user_id = :userId");
        addIfPresent(retained, userId, "artist applications",
                "SELECT COUNT(*) FROM artist_applications WHERE applicant_id = :userId");
        addIfPresent(retained, userId, "curator applications",
                "SELECT COUNT(*) FROM curator_applications WHERE applicant_id = :userId");
        addIfPresent(retained, userId, "issued curator invitations",
                "SELECT COUNT(*) FROM curator_invitations WHERE invited_by_id = :userId");
        addIfPresent(retained, userId, "artist invitations",
                "SELECT COUNT(*) FROM artist_invitations WHERE invited_by_id = :userId");
        addIfPresent(retained, userId, "institutions",
                "SELECT COUNT(*) FROM institutions WHERE created_by_id = :userId");
        addIfPresent(retained, userId, "institution representations",
                "SELECT COUNT(*) FROM institution_representatives WHERE user_id = :userId");
        addIfPresent(retained, userId, "artworks",
                "SELECT COUNT(*) FROM artworks WHERE artist_id = :userId");
        addIfPresent(retained, userId, "artwork submissions",
                "SELECT COUNT(*) FROM artwork_submissions WHERE owner_id = :userId");
        addIfPresent(retained, userId, "auctions",
                "SELECT COUNT(*) FROM auctions WHERE artist_id = :userId OR winner_id = :userId");
        addIfPresent(retained, userId, "auction bids",
                "SELECT COUNT(*) FROM auction_bids WHERE bidder_id = :userId");
        addIfPresent(retained, userId, "commissions",
                "SELECT COUNT(*) FROM commission_requests WHERE buyer_id = :userId OR artist_id = :userId");
        addIfPresent(retained, userId, "sale reservations",
                "SELECT COUNT(*) FROM artwork_reservations WHERE buyer_id = :userId");
        addIfPresent(retained, userId, "purchase agreements",
                "SELECT COUNT(*) FROM purchase_agreements WHERE buyer_id = :userId OR recorded_by = :userId");
        addIfPresent(retained, userId, "commercial transactions",
                "SELECT COUNT(*) FROM commercial_transactions WHERE buyer_id = :userId OR artist_id = :userId");
        addIfPresent(retained, userId, "transaction reviews",
                "SELECT COUNT(*) FROM transaction_reviews WHERE reviewer_id = :userId OR reviewee_id = :userId");
        addIfPresent(retained, userId, "reports",
                "SELECT COUNT(*) FROM reports WHERE reporter_id = :userId");
        addIfPresent(retained, userId, "conversation messages",
                "SELECT COUNT(*) FROM messages WHERE sender_id = :userId");
        addIfPresent(retained, userId, "conversations",
                "SELECT COUNT(*) FROM conversation_participants WHERE user_id = :userId");
        addIfPresent(retained, userId, "accounts suspended by this administrator",
                "SELECT COUNT(*) FROM users WHERE suspended_by = :userId");
        return List.copyOf(retained);
    }

    public void anonymizeIdentityOwnedData(UUID userId) {
        artistProfileRepository.findById(userId).ifPresent(ArtistProfile::anonymize);
        execute("""
                UPDATE artist_applications
                SET display_name = 'Deleted User',
                    location = NULL,
                    website_url = NULL,
                    portfolio_urls = '[]',
                    statement = '[anonymized]'
                WHERE applicant_id = :userId
                """, userId);
        execute("""
                UPDATE curator_applications
                SET curatorial_bio = '[anonymized]',
                    affiliated_institution = NULL,
                    portfolio_urls = '[]'
                WHERE applicant_id = :userId
                """, userId);
        execute("DELETE FROM email_verification_tokens WHERE user_id = :userId", userId);
        execute("DELETE FROM phone_verification_otps WHERE user_id = :userId", userId);
        execute("DELETE FROM password_reset_tokens WHERE user_id = :userId", userId);
        execute("DELETE FROM oauth_phone_tickets WHERE user_id = :userId", userId);
        execute("DELETE FROM oauth_identities WHERE user_id = :userId", userId);
        execute("DELETE FROM notification_preferences WHERE recipient_id = :userId", userId);
        execute("DELETE FROM recommendation_preferences WHERE user_id = :userId", userId);
    }

    public void deleteEligibleAccount(UUID userId) {
        execute("DELETE FROM refresh_tokens WHERE user_id = :userId", userId);
        execute("DELETE FROM email_verification_tokens WHERE user_id = :userId", userId);
        execute("DELETE FROM phone_verification_otps WHERE user_id = :userId", userId);
        execute("DELETE FROM password_reset_tokens WHERE user_id = :userId", userId);
        execute("DELETE FROM oauth_phone_tickets WHERE user_id = :userId", userId);
        execute("DELETE FROM oauth_identities WHERE user_id = :userId", userId);
        execute("DELETE FROM notification_preferences WHERE recipient_id = :userId", userId);
        execute("""
                DELETE FROM notification_email_attempts
                WHERE delivery_id IN (
                    SELECT id FROM notification_email_deliveries WHERE recipient_id = :userId
                )
                """, userId);
        execute("DELETE FROM notification_email_deliveries WHERE recipient_id = :userId", userId);
        execute("DELETE FROM notifications WHERE recipient_id = :userId", userId);
        execute("DELETE FROM recommendation_preferences WHERE user_id = :userId", userId);
        execute("DELETE FROM user_blocks WHERE blocker_id = :userId OR blocked_id = :userId", userId);
        execute("DELETE FROM artist_profiles WHERE user_id = :userId", userId);
        execute("DELETE FROM account_lifecycle_events WHERE user_id = :userId", userId);
        execute("DELETE FROM user_roles WHERE user_id = :userId", userId);
        execute("DELETE FROM users WHERE id = :userId", userId);
        entityManager.flush();
        entityManager.clear();
    }

    private Map<String, Object> accountMap(UserAccount user) {
        Map<String, Object> account = new LinkedHashMap<>();
        account.put("id", user.getId());
        account.put("email", user.getEmail());
        account.put("phoneNumber", user.getPhoneNumber());
        account.put("firstName", user.getFirstName());
        account.put("lastName", user.getLastName());
        account.put("bio", user.getBio());
        account.put("emailVerified", user.isEmailVerified());
        account.put("phoneVerified", user.isPhoneVerified());
        account.put("accountStatus", user.getAccountStatus());
        return account;
    }

    private Map<String, Object> roleMap(UserRole role) {
        Map<String, Object> mapped = new LinkedHashMap<>();
        mapped.put("roleType", role.getRoleType());
        mapped.put("authorizationState", role.getAuthorizationState());
        return mapped;
    }

    private Map<String, Object> artistProfileMap(ArtistProfile profile) {
        Map<String, Object> mapped = new LinkedHashMap<>();
        mapped.put("displayName", profile.getDisplayName());
        mapped.put("headline", profile.getHeadline());
        mapped.put("bio", profile.getBio());
        mapped.put("location", profile.getLocation());
        mapped.put("primaryMedium", profile.getPrimaryMedium());
        mapped.put("websiteUrl", profile.getWebsiteUrl());
        mapped.put("socialLinks", profile.getSocialLinks());
        mapped.put("portfolioUrls", profile.getPortfolioUrls());
        mapped.put("visibility", profile.getVisibility());
        return mapped;
    }

    private void addIfPresent(List<String> retained, UUID userId, String label, String sql) {
        if (count(sql, userId) > 0) {
            retained.add(label);
        }
    }

    private List<Map<String, Object>> rows(String sql, UUID userId, String... keys) {
        @SuppressWarnings("unchecked")
        List<Object[]> results = entityManager.createNativeQuery(sql)
                .setParameter("userId", userId)
                .getResultList();
        List<Map<String, Object>> mapped = new ArrayList<>();
        for (Object row : results) {
            Object[] values = row instanceof Object[] array ? array : new Object[]{row};
            Map<String, Object> item = new LinkedHashMap<>();
            for (int i = 0; i < keys.length && i < values.length; i++) {
                item.put(keys[i], values[i] == null ? null : values[i].toString());
            }
            mapped.add(item);
        }
        return mapped;
    }

    private long count(String sql, UUID userId) {
        Number result = (Number) entityManager.createNativeQuery(sql)
                .setParameter("userId", userId)
                .getSingleResult();
        return result.longValue();
    }

    private void execute(String sql, UUID userId) {
        entityManager.createNativeQuery(sql)
                .setParameter("userId", userId)
                .executeUpdate();
    }
}
