package com.artcenter.communication.infrastructure;

import com.artcenter.communication.domain.Message;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findAllByConversation_IdOrderByCreatedAtAscIdAsc(UUID conversationId);

    Optional<Message> findFirstByConversation_IdOrderByCreatedAtDescIdDesc(UUID conversationId);

    List<Message> findAllByConversation_IdAndModerationHiddenFalseOrderByCreatedAtAscIdAsc(
            UUID conversationId
    );
}