package com.artcenter.communication.infrastructure;

import com.artcenter.communication.domain.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findAllByConversation_IdOrderByCreatedAtAscIdAsc(UUID conversationId);

    Optional<Message> findFirstByConversation_IdOrderByCreatedAtDescIdDesc(UUID conversationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Message m where m.id = :id")
    Optional<Message> findByIdForUpdate(@Param("id") UUID id);

    List<Message> findAllByConversation_IdAndModerationHiddenFalseOrderByCreatedAtAscIdAsc(
            UUID conversationId
    );
}