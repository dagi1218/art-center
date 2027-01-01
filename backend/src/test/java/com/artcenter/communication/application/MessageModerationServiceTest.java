
package com.artcenter.communication.application;

import com.artcenter.communication.domain.Conversation;
import com.artcenter.communication.domain.Message;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.infrastructure.MessageRepository;
import com.artcenter.common.exception.DomainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessageModerationServiceTest {

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private MessageModerationService service;

    @BeforeEach
    void setUp() {
        service = new MessageModerationService(messageRepository, eventPublisher);
    }

    @Test
    void shouldHideMessageAndPublishModerationNotification() {
        UUID senderId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();

        Message message = mock(Message.class);
        when(message.getSenderId()).thenReturn(senderId);
        when(messageRepository.findById(messageId))
                .thenReturn(Optional.of(message));

        service.hideMessage(messageId, reportId);

        verify(message).hideForModeration();
        verify(messageRepository).save(message);

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);

        verify(eventPublisher).publishEvent(eventCaptor.capture());

        assertInstanceOf(PlatformNotificationEvent.class, eventCaptor.getValue());

        PlatformNotificationEvent notification =
                (PlatformNotificationEvent) eventCaptor.getValue();

        assertEquals(NotificationCategory.MODERATION, notification.category());
        assertEquals(senderId, notification.recipientId());
        assertEquals("MODERATION_ACTION", notification.sourceEventType());
        assertEquals(reportId.toString(), notification.sourceEventId());
    }

    @Test
    void shouldNotPublishNotificationWhenMessageDoesNotExist() {
        UUID messageId = UUID.randomUUID();

        when(messageRepository.findById(messageId))
                .thenReturn(Optional.empty());

        assertThrows(DomainException.class,
                () -> service.hideMessage(messageId, UUID.randomUUID()));

        verify(messageRepository, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }
}
