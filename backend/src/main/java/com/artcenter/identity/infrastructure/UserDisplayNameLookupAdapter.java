package com.artcenter.identity.infrastructure;

import com.artcenter.identity.application.UserDisplayNameLookupPort;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class UserDisplayNameLookupAdapter implements UserDisplayNameLookupPort {

    private final UserAccountRepository userAccountRepository;

    public UserDisplayNameLookupAdapter(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    public Optional<String> findDisplayNameById(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return userAccountRepository.findById(userId)
                .map(u -> (u.getFirstName() + " " + u.getLastName()).trim());
    }
}
