
package com.artcenter.communication.blocking.service;

import com.artcenter.communication.blocking.entity.UserBlock;
import com.artcenter.communication.blocking.exception.UserBlockedException;
import com.artcenter.communication.blocking.repository.UserBlockRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class UserBlockService {

    private final UserBlockRepository userBlockRepository;

    public UserBlockService(UserBlockRepository userBlockRepository) {
        this.userBlockRepository = userBlockRepository;
    }

    @Transactional
    public void blockUser(UUID blockerId, UUID blockedId) {

        validateUsers(blockerId, blockedId);

        if (!userBlockRepository.existsByBlockerIdAndBlockedId(
                blockerId, blockedId)) {

            userBlockRepository.save(
                    new UserBlock(blockerId, blockedId)
            );
        }
    }

    @Transactional
    public void unblockUser(UUID blockerId, UUID blockedId) {

        validateUsers(blockerId, blockedId);

        userBlockRepository.deleteByBlockerIdAndBlockedId(
                blockerId, blockedId
        );
    }

    @Transactional(readOnly = true)
    public boolean isBlocked(UUID blockerId, UUID blockedId) {

        return userBlockRepository.existsByBlockerIdAndBlockedId(
                blockerId, blockedId
        );
    }

    @Transactional(readOnly = true)
    public List<UserBlock> getBlockedUsers(UUID blockerId) {

        if (blockerId == null) {
            throw new IllegalArgumentException("Blocker ID is required.");
        }

        return userBlockRepository.findAllByBlockerId(blockerId);
    }

    @Transactional(readOnly = true)
    public boolean canInitiateDirectConversation(
            UUID senderId,
            UUID recipientId
    ) {

        validateUsers(senderId, recipientId);

        return !userBlockRepository.existsByBlockerIdAndBlockedId(
                recipientId, senderId
        );
    }

    @Transactional(readOnly = true)
    public void ensureCanInitiateDirectConversation(
            UUID senderId,
            UUID recipientId
    ) {

        if (!canInitiateDirectConversation(senderId, recipientId)) {
            throw new UserBlockedException();
        }
    }

    @Transactional(readOnly = true)
    public void ensureCanInitiateInquiry(
            UUID senderId,
            UUID recipientId
    ) {

        ensureCanInitiateDirectConversation(senderId, recipientId);
    }

    private void validateUsers(UUID firstUserId, UUID secondUserId) {

        if (firstUserId == null || secondUserId == null) {
            throw new IllegalArgumentException("User IDs are required.");
        }

        if (firstUserId.equals(secondUserId)) {
            throw new IllegalArgumentException(
                    "You cannot block your own account."
            );
        }
    }
}
