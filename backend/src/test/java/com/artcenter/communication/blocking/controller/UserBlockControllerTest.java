
package com.artcenter.communication.blocking.controller;

import com.artcenter.communication.blocking.dto.BlockUserRequest;
import com.artcenter.communication.blocking.service.UserBlockService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserBlockControllerTest {

    @Mock
    private UserBlockService userBlockService;

    @InjectMocks
    private UserBlockController userBlockController;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(UUID userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken(
                        userId.toString(), null, "ROLE_USER"
                )
        );
    }

    private void authenticateAs(String identity) {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken(
                        identity, null, "ROLE_USER"
                )
        );
    }

    @Test
    void shouldBlockUserUsingAuthenticatedAccountId() {
        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        authenticate(blockerId);

        ResponseEntity<Void> response =
                userBlockController.blockUser(new BlockUserRequest(blockedId));

        assertEquals(204, response.getStatusCode().value());
        verify(userBlockService).blockUser(blockerId, blockedId);
    }

    @Test
    void shouldUnblockUserUsingAuthenticatedAccountId() {
        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        authenticate(blockerId);

        ResponseEntity<Void> response =
                userBlockController.unblockUser(blockedId);

        assertEquals(204, response.getStatusCode().value());
        verify(userBlockService).unblockUser(blockerId, blockedId);
    }

    @Test
    void shouldRetrieveAuthenticatedUsersBlockList() {
        UUID blockerId = UUID.randomUUID();

        authenticate(blockerId);

        when(userBlockService.getBlockedUsers(blockerId))
                .thenReturn(List.of());

        ResponseEntity<?> response =
                userBlockController.getBlockedUsers();

        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());

        verify(userBlockService).getBlockedUsers(blockerId);
    }

    @Test
    void shouldRejectUnauthenticatedUser() {
        SecurityContextHolder.clearContext();

        assertThrows(
                AccessDeniedException.class,
                () -> userBlockController.getBlockedUsers()
        );

        verifyNoInteractions(userBlockService);
    }

    @Test
    void shouldRejectUnauthenticatedBlockRequest() {
        SecurityContextHolder.clearContext();

        assertThrows(
                AccessDeniedException.class,
                () -> userBlockController.blockUser(
                        new BlockUserRequest(UUID.randomUUID())
                )
        );

        verifyNoInteractions(userBlockService);
    }

    @Test
    void shouldRejectUnauthenticatedUnblockRequest() {
        SecurityContextHolder.clearContext();

        assertThrows(
                AccessDeniedException.class,
                () -> userBlockController.unblockUser(UUID.randomUUID())
        );

        verifyNoInteractions(userBlockService);
    }

    @Test
    void shouldRejectAuthenticatedUserWithInvalidUuidIdentity() {
        authenticateAs("invalid-user-id");

        assertThrows(
                AccessDeniedException.class,
                () -> userBlockController.getBlockedUsers()
        );

        verifyNoInteractions(userBlockService);
    }

    @Test
    void shouldRejectInvalidIdentityWhenBlockingUser() {
        authenticateAs("invalid-user-id");

        assertThrows(
                AccessDeniedException.class,
                () -> userBlockController.blockUser(
                        new BlockUserRequest(UUID.randomUUID())
                )
        );

        verifyNoInteractions(userBlockService);
    }

    @Test
    void shouldRejectAnonymousUser() {
        authenticateAs("anonymousUser");

        assertThrows(
                AccessDeniedException.class,
                () -> userBlockController.getBlockedUsers()
        );

        verifyNoInteractions(userBlockService);
    }

    @Test
    void shouldRejectBlankUserIdentity() {
        authenticateAs("");

        assertThrows(
                AccessDeniedException.class,
                () -> userBlockController.getBlockedUsers()
        );

        verifyNoInteractions(userBlockService);
    }
}
