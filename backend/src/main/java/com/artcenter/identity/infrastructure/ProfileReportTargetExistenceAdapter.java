package com.artcenter.identity.infrastructure;

import com.artcenter.common.ports.ReportTargetExistencePort;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ProfileReportTargetExistenceAdapter implements ReportTargetExistencePort {
    private final UserAccountRepository userAccountRepository;

    public ProfileReportTargetExistenceAdapter(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    public String supportedTargetType() {
        return "PROFILE";
    }

    @Override
    public boolean exists(UUID targetId) {
        return userAccountRepository.existsById(targetId);
    }
}
