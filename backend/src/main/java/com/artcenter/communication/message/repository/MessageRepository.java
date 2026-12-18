package com.artcenter.communication.message.repository;

import com.artcenter.communication.message.entity.Message;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findAllByConversation_IdOrderByCreatedAtAscIdAsc(
            UUID conversationId
    );
}