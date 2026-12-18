
package com.artcenter.communication.conversation.repository;

import com.artcenter.communication.conversation.entity.ConversationParticipant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationParticipantRepository
        extends JpaRepository<ConversationParticipant, UUID> {

    List<ConversationParticipant> findAllByUserId(UUID userId);

    List<ConversationParticipant> findAllByUserIdAndArchived(
            UUID userId,
            boolean archived
    );

    Optional<ConversationParticipant> findByConversation_IdAndUserId(
            UUID conversationId,
            UUID userId
    );

    List<ConversationParticipant> findAllByConversation_Id(
            UUID conversationId
    );

    boolean existsByConversation_IdAndUserId(
            UUID conversationId,
            UUID userId
    );
}
