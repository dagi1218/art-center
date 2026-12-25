package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Returns the authenticated account profile and currently ACTIVE roles (ART-17, ART-20).
 */
@Service
public class CurrentAccountService {

    private final CurrentUserPort currentUserPort;
    private final UserAccountRepository userAccountRepository;

    public CurrentAccountService(
            CurrentUserPort currentUserPort,
            UserAccountRepository userAccountRepository
    ) {
        this.currentUserPort = currentUserPort;
        this.userAccountRepository = userAccountRepository;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse currentProfile() {
        AuthenticatedUserSummary current = currentUserPort.requireCurrentUser();
        UserAccount user = userAccountRepository.findById(current.id())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.UNAUTHORIZED,
                        "UNAUTHENTICATED",
                        "Authentication is required."
                ));
        return UserProfileResponse.from(user, current.activeRoles());
    }
}
