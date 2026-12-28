package com.artcenter.identity.application;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Read-only obligation lookup for ART-21. Other modules keep ownership of their tables.
 */
@Component
public class AccountObligationQuery {

    private final EntityManager entityManager;

    public AccountObligationQuery(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public List<String> outstandingObligations(UUID userId) {
        List<String> obligations = new ArrayList<>();
        if (count("""
                SELECT COUNT(*) FROM auctions
                WHERE artist_id = :userId
                  AND status IN ('PENDING_REVIEW', 'APPROVED', 'SCHEDULED', 'ACTIVE')
                """, userId) > 0) {
            obligations.add("unresolved auctions");
        }
        if (count("""
                SELECT COUNT(*) FROM auction_bids b
                JOIN auctions a ON a.id = b.auction_id
                WHERE b.bidder_id = :userId
                  AND b.status = 'ACTIVE'
                  AND a.status = 'ACTIVE'
                """, userId) > 0) {
            obligations.add("active auction bids");
        }
        if (count("""
                SELECT COUNT(*) FROM auctions
                WHERE status = 'CLOSED'
                  AND winner_id IS NOT NULL
                  AND (winner_id = :userId OR artist_id = :userId)
                """, userId) > 0) {
            obligations.add("auction delivery obligations");
        }
        if (count("""
                SELECT COUNT(*) FROM commission_requests
                WHERE (buyer_id = :userId OR artist_id = :userId)
                  AND status NOT IN ('COMPLETED', 'CANCELLED')
                """, userId) > 0) {
            obligations.add("open commissions");
        }
        if (count("""
                SELECT COUNT(*) FROM artwork_reservations r
                JOIN artworks a ON a.id = r.artwork_id
                WHERE r.status = 'ACTIVE'
                  AND (r.buyer_id = :userId OR a.artist_id = :userId)
                """, userId) > 0) {
            obligations.add("active sale reservations");
        }
        if (count("""
                SELECT COUNT(*) FROM commercial_transactions
                WHERE status = 'AWAITING_CONFIRMATION'
                  AND (buyer_id = :userId OR artist_id = :userId)
                """, userId) > 0) {
            obligations.add("pending delivery confirmations");
        }
        return List.copyOf(obligations);
    }

    private long count(String sql, UUID userId) {
        Number result = (Number) entityManager.createNativeQuery(sql)
                .setParameter("userId", userId)
                .getSingleResult();
        return result.longValue();
    }
}
