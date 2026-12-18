
package com.artcenter.communication.blocking.repository;

import com.artcenter.communication.blocking.entity.UserBlock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserBlockRepository
        extends JpaRepository<UserBlock, UUID> {

    Optional<UserBlock> findByBlockerIdAndBlockedId(
            UUID blockerId,
            UUID blockedId
    );

    List<UserBlock> findAllByBlockerId(UUID blockerId);

    boolean existsByBlockerIdAndBlockedId(
            UUID blockerId,
            UUID blockedId
    );

    void deleteByBlockerIdAndBlockedId(
            UUID blockerId,
            UUID blockedId
    );
}
