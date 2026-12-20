package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.PhoneVerificationOtp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PhoneVerificationOtpRepository extends JpaRepository<PhoneVerificationOtp, UUID> {
    Optional<PhoneVerificationOtp> findFirstByPhoneNumberAndUsedAtIsNullOrderByCreatedAtDesc(String phoneNumber);

    List<PhoneVerificationOtp> findAllByUserIdAndUsedAtIsNull(UUID userId);

    long countByPhoneNumberAndCreatedAtAfter(String phoneNumber, Instant createdAt);
}
