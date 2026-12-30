package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.OAuthPhoneTicket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OAuthPhoneTicketRepository extends JpaRepository<OAuthPhoneTicket, UUID> {
    Optional<OAuthPhoneTicket> findByTokenHash(String tokenHash);

    List<OAuthPhoneTicket> findAllByUserIdAndUsedAtIsNull(UUID userId);
}
