
package com.artcenter.auction.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BidEligibilityValidatorTest {

    private BidEligibilityValidator validator;

    @BeforeEach
    void setUp() {
        validator = new BidEligibilityValidator();
    }

    @Test
    void shouldAllowActiveVerifiedBuyer() {
        AuthenticatedUserSummary buyer = createBuyer(
                true,
                true,
                "ACTIVE",
                Set.of("BUYER")
        );

        assertThatCode(() -> validator.validate(buyer))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldRejectInactiveAccount() {
        AuthenticatedUserSummary buyer = createBuyer(
                true,
                true,
                "PENDING_VERIFICATION",
                Set.of("BUYER")
        );

        assertThatThrownBy(() -> validator.validate(buyer))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Your account must be active");
    }

    @Test
    void shouldRejectBuyerWithoutBothVerifiedContacts() {
        AuthenticatedUserSummary buyer = createBuyer(
                true,
                false,
                "ACTIVE",
                Set.of("BUYER")
        );

        assertThatThrownBy(() -> validator.validate(buyer))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Verify both your email and phone");
    }

    @Test
    void shouldRejectUserWithoutBuyerRole() {
        AuthenticatedUserSummary user = createBuyer(
                true,
                true,
                "ACTIVE",
                Set.of("ARTIST")
        );

        assertThatThrownBy(() -> validator.validate(user))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Only registered buyers");
    }

    private AuthenticatedUserSummary createBuyer(
            boolean emailVerified,
            boolean phoneVerified,
            String accountStatus,
            Set<String> roles
    ) {
        return new AuthenticatedUserSummary(
                UUID.randomUUID(),
                "buyer@example.com",
                emailVerified,
                phoneVerified,
                accountStatus,
                roles
        );
    }
}
