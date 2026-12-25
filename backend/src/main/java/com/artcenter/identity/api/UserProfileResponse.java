package com.artcenter.identity.api;

import com.artcenter.identity.domain.UserAccount;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Set;
import java.util.UUID;

/**
 * Safe account projection returned by identity endpoints. Password data is deliberately omitted.
 */
public record UserProfileResponse(
        UUID id,
        String email,
        String phoneNumber,
        String firstName,
        String lastName,
        boolean emailVerified,
        boolean phoneVerified,
        String accountStatus,
        Set<String> roles,
        @JsonInclude(JsonInclude.Include.NON_NULL) String bio
) {
    public UserProfileResponse(
            UUID id,
            String email,
            String phoneNumber,
            String firstName,
            String lastName,
            boolean emailVerified,
            boolean phoneVerified,
            String accountStatus,
            Set<String> roles
    ) {
        this(id, email, phoneNumber, firstName, lastName, emailVerified, phoneVerified, accountStatus, roles, null);
    }

    public static UserProfileResponse from(UserAccount user, Set<String> roles) {
        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getFirstName(),
                user.getLastName(),
                user.isEmailVerified(),
                user.isPhoneVerified(),
                user.getAccountStatus(),
                roles,
                user.getBio()
        );
    }
}
