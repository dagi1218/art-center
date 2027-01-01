
package com.artcenter.auction.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class BidEligibilityValidator {

    public void validate(AuthenticatedUserSummary user) {

        if (!"ACTIVE".equals(user.accountStatus())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "BIDDER_ACCOUNT_INACTIVE",
                    "Your account must be active to place a bid."
            );
        }

        if (!user.isContactVerified()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "BIDDER_CONTACT_NOT_VERIFIED",
                    "Verify both your email and phone number before bidding."
            );
        }

        if (!user.hasRole("BUYER")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "BUYER_ROLE_REQUIRED",
                    "Only registered buyers can place bids."
            );
        }
    }
}
