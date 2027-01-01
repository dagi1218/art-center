package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthorizationServiceTest {

    @Test
    void requireRoleAllowsAnActiveRoleAndRejectsAMissingRole() {
        CurrentUserPort currentUserPort = mock(CurrentUserPort.class);
        AuthenticatedUserSummary artist = new AuthenticatedUserSummary(
                UUID.randomUUID(),
                "artist@example.com",
                true,
                true,
                "ACTIVE",
                Set.of("BUYER", "ARTIST")
        );
        when(currentUserPort.requireCurrentUser()).thenReturn(artist);
        AuthorizationService authorizationService = new AuthorizationService(currentUserPort);

        assertThat(authorizationService.requireRole("ARTIST").id()).isEqualTo(artist.id());
        assertThatThrownBy(() -> authorizationService.requireRole("ADMIN"))
                .isInstanceOf(DomainException.class)
                .satisfies(exception -> {
                    DomainException domainException = (DomainException) exception;
                    assertThat(domainException.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(domainException.getCode()).isEqualTo("FORBIDDEN");
                });
    }

    @Test
    void requireAnyRoleAcceptsOneMatchingActiveRole() {
        CurrentUserPort currentUserPort = mock(CurrentUserPort.class);
        AuthenticatedUserSummary curator = new AuthenticatedUserSummary(
                UUID.randomUUID(),
                "curator@example.com",
                true,
                true,
                "ACTIVE",
                Set.of("BUYER", "CURATOR")
        );
        when(currentUserPort.requireCurrentUser()).thenReturn(curator);
        AuthorizationService authorizationService = new AuthorizationService(currentUserPort);

        assertThat(authorizationService.requireAnyRole("ADMIN", "CURATOR").hasRole("CURATOR")).isTrue();
        assertThatThrownBy(() -> authorizationService.requireAnyRole("ARTIST", "ADMIN"))
                .isInstanceOf(DomainException.class)
                .satisfies(exception -> assertThat(((DomainException) exception).getStatus())
                        .isEqualTo(HttpStatus.FORBIDDEN));
    }
}
