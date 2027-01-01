package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.AccountLifecycleEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AccountLifecycleEventRepository extends JpaRepository<AccountLifecycleEvent, UUID> {
}
