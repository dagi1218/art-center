package com.artcenter.common.ports;

import java.util.UUID;

public interface AccountModerationPort {
    void suspendAccount(UUID accountId, UUID reportId);
}