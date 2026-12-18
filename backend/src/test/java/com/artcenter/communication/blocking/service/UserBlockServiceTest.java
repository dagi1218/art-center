
package com.artcenter.communication.blocking.service;

import com.artcenter.communication.blocking.entity.UserBlock;
import com.artcenter.communication.blocking.exception.UserBlockedException;
import com.artcenter.communication.blocking.repository.UserBlockRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserBlockServiceTest {

    @Mock
    private UserBlockRepository userBlockRepository;

    @InjectMocks
    private UserBlockService userBlockService;

    @Test
    void shouldBlockUser() {

        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        when(userBlockRepository.existsByBlockerIdAndBlockedId(
                blockerId, blockedId
        )).thenReturn(false);

        userBlockService.blockUser(blockerId, blockedId);

        verify(userBlockRepository).save(any(UserBlock.class));
    }

    @Test
    void shouldNotCreateDuplicateBlock() {

        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        when(userBlockRepository.existsByBlockerIdAndBlockedId(
                blockerId, blockedId
        )).thenReturn(true);

        userBlockService.blockUser(blockerId, blockedId);

        verify(userBlockRepository, never()).save(any(UserBlock.class));
    }

    @Test
    void shouldRejectSelfBlocking() {

        UUID userId = UUID.randomUUID();

        assertThrows(
                IllegalArgumentException.class,
                () -> userBlockService.blockUser(userId, userId)
        );

        verifyNoInteractions(userBlockRepository);
    }

    @Test
    void shouldPreventBlockedUserFromStartingConversation() {

        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        when(userBlockRepository.existsByBlockerIdAndBlockedId(
                blockerId, blockedId
        )).thenReturn(true);

        assertFalse(
                userBlockService.canInitiateDirectConversation(
                        blockedId, blockerId
                )
        );
    }

    @Test
    void shouldAllowConversationWhenNoBlockExists() {

        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        when(userBlockRepository.existsByBlockerIdAndBlockedId(
                recipientId, senderId
        )).thenReturn(false);

        assertTrue(
                userBlockService.canInitiateDirectConversation(
                        senderId, recipientId
                )
        );
    }

    @Test
    void shouldAllowConversationAfterUnblockingUser() {

        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        userBlockService.unblockUser(blockerId, blockedId);

        when(userBlockRepository.existsByBlockerIdAndBlockedId(
                blockerId, blockedId
        )).thenReturn(false);

        assertTrue(
                userBlockService.canInitiateDirectConversation(
                        blockedId, blockerId
                )
        );

        verify(userBlockRepository).deleteByBlockerIdAndBlockedId(
                blockerId, blockedId
        );
    }

    @Test
    void shouldThrowExceptionWhenBlockedUserTriesToStartConversation() {

        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        when(userBlockRepository.existsByBlockerIdAndBlockedId(
                blockerId, blockedId
        )).thenReturn(true);

        assertThrows(
                UserBlockedException.class,
                () -> userBlockService.ensureCanInitiateDirectConversation(
                        blockedId, blockerId
                )
        );
    }

    @Test
    void shouldAllowConversationWhenUserIsNotBlocked() {

        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        when(userBlockRepository.existsByBlockerIdAndBlockedId(
                recipientId, senderId
        )).thenReturn(false);

        assertDoesNotThrow(
                () -> userBlockService.ensureCanInitiateDirectConversation(
                        senderId, recipientId
                )
        );
    }

    // INQUIRY BLOCKING TESTS

    @Test
    void shouldPreventBlockedUserFromInitiatingInquiry() {

        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        when(userBlockRepository.existsByBlockerIdAndBlockedId(
                blockerId, blockedId
        )).thenReturn(true);

        assertThrows(
                UserBlockedException.class,
                () -> userBlockService.ensureCanInitiateInquiry(
                        blockedId, blockerId
                )
        );
    }

    @Test
    void shouldAllowInquiryWhenNoBlockExists() {

        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        when(userBlockRepository.existsByBlockerIdAndBlockedId(
                recipientId, senderId
        )).thenReturn(false);

        assertDoesNotThrow(
                () -> userBlockService.ensureCanInitiateInquiry(
                        senderId, recipientId
                )
        );
    }

    @Test
    void shouldAllowInquiryAfterUnblockingUser() {

        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        when(userBlockRepository.existsByBlockerIdAndBlockedId(
                blockerId, blockedId
        )).thenReturn(false);

        assertDoesNotThrow(
                () -> userBlockService.ensureCanInitiateInquiry(
                        blockedId, blockerId
                )
        );
    }

    @Test
    void shouldRejectInquiryWhenUserIdsAreNull() {

        assertThrows(
                IllegalArgumentException.class,
                () -> userBlockService.ensureCanInitiateInquiry(
                        null, UUID.randomUUID()
                )
        );

        verifyNoInteractions(userBlockRepository);
    }
}
