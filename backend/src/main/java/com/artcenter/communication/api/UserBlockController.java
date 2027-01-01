package com.artcenter.communication.api;

import com.artcenter.communication.application.UserBlockService;
import com.artcenter.communication.domain.UserBlock;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users/blocks")
@Tag(name = "Communication", description = "Direct conversations, messaging, and account blocking")
public class UserBlockController {

    private final UserBlockService userBlockService;

    public UserBlockController(UserBlockService userBlockService) {
        this.userBlockService = userBlockService;
    }

    @PostMapping
    @Operation(summary = "Block another user from initiating direct conversations (ART-10)")
    public ResponseEntity<Void> blockUser(@Valid @RequestBody BlockUserRequest request) {
        UUID blockerId = CommunicationPrincipalResolver.requireAuthenticatedUserId();
        userBlockService.blockUser(blockerId, request.userId());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{userId}")
    @Operation(summary = "Unblock a previously blocked user (ART-10)")
    public ResponseEntity<Void> unblockUser(@PathVariable UUID userId) {
        UUID blockerId = CommunicationPrincipalResolver.requireAuthenticatedUserId();
        userBlockService.unblockUser(blockerId, userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    @Operation(summary = "List accounts blocked by the authenticated caller (ART-10)")
    public ResponseEntity<List<BlockedUserResponse>> getBlockedUsers() {
        UUID blockerId = CommunicationPrincipalResolver.requireAuthenticatedUserId();
        List<BlockedUserResponse> response = userBlockService.getBlockedUsers(blockerId)
                .stream()
                .map(this::toResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    private BlockedUserResponse toResponse(UserBlock userBlock) {
        return new BlockedUserResponse(userBlock.getBlockedId(), userBlock.getCreatedAt());
    }
}
