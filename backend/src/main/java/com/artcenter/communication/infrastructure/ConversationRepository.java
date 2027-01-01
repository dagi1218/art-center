package com.artcenter.communication.infrastructure;

import com.artcenter.communication.domain.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    @Query("""
            SELECT c
            FROM Conversation c
            WHERE EXISTS (
                SELECT p1.id
                FROM ConversationParticipant p1
                WHERE p1.conversation = c
                  AND p1.userId = :firstUserId
            )
            AND EXISTS (
                SELECT p2.id
                FROM ConversationParticipant p2
                WHERE p2.conversation = c
                  AND p2.userId = :secondUserId
            )
            AND (
                (:artworkId IS NULL AND c.artworkId IS NULL)
                OR c.artworkId = :artworkId
            )
            AND (
                SELECT COUNT(p3.id)
                FROM ConversationParticipant p3
                WHERE p3.conversation = c
            ) = 2
            """)
    Optional<Conversation> findDirectConversation(
            @Param("firstUserId") UUID firstUserId,
            @Param("secondUserId") UUID secondUserId,
            @Param("artworkId") UUID artworkId
    );
}
