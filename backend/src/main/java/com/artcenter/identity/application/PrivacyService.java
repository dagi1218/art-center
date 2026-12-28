package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.PrivacyDeleteRequest;
import com.artcenter.identity.api.PrivacyRequestResponse;
import com.artcenter.identity.domain.AccountLifecycleEvent;
import com.artcenter.identity.domain.PrivacyRequest;
import com.artcenter.identity.domain.RefreshToken;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.AccountLifecycleEventRepository;
import com.artcenter.identity.infrastructure.PrivacyRequestRepository;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Personal-data access, export, deletion, and anonymization (ART-22, ART-97).
 */
@Service
public class PrivacyService {

    private final CurrentUserPort currentUserPort;
    private final UserAccountRepository userAccountRepository;
    private final PrivacyRequestRepository privacyRequestRepository;
    private final PrivacyPersonalDataQuery personalDataQuery;
    private final AccountObligationQuery obligationQuery;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccountLifecycleEventRepository lifecycleEventRepository;
    private final AuditTrailPort auditTrailPort;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

    public PrivacyService(
            CurrentUserPort currentUserPort,
            UserAccountRepository userAccountRepository,
            PrivacyRequestRepository privacyRequestRepository,
            PrivacyPersonalDataQuery personalDataQuery,
            AccountObligationQuery obligationQuery,
            RefreshTokenRepository refreshTokenRepository,
            AccountLifecycleEventRepository lifecycleEventRepository,
            AuditTrailPort auditTrailPort,
            PasswordEncoder passwordEncoder,
            ObjectMapper objectMapper
    ) {
        this.currentUserPort = currentUserPort;
        this.userAccountRepository = userAccountRepository;
        this.privacyRequestRepository = privacyRequestRepository;
        this.personalDataQuery = personalDataQuery;
        this.obligationQuery = obligationQuery;
        this.refreshTokenRepository = refreshTokenRepository;
        this.lifecycleEventRepository = lifecycleEventRepository;
        this.auditTrailPort = auditTrailPort;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Object> currentPersonalData() {
        UserAccount user = requireCurrentAccount();
        auditTrailPort.record(
                user.getId(),
                "PERSONAL_DATA_ACCESSED",
                "USER",
                user.getId().toString(),
                null,
                user.getAccountStatus(),
                "Account owner viewed personal data"
        );
        return personalDataQuery.snapshot(user);
    }

    @Transactional
    public PrivacyRequestResponse exportPersonalData(String password) {
        UserAccount user = requireCurrentAccount();
        requirePassword(user, password);

        PrivacyRequest request = privacyRequestRepository.save(
                new PrivacyRequest(UUID.randomUUID(), user.getId(), "EXPORT")
        );
        Map<String, Object> bundle = personalDataQuery.snapshot(user);
        bundle.put("exportedAt", request.getCreatedAt() == null ? java.time.Instant.now().toString() : request.getCreatedAt().toString());
        request.complete(
                "Personal data export completed.",
                writeJson(personalDataQuery.retainedRecords(user.getId())),
                writeJson(bundle)
        );
        audit(user.getId(), "PERSONAL_DATA_EXPORTED", "EXPORT", "Account owner exported personal data");
        return toResponse(request, true);
    }

    @Transactional
    public PrivacyRequestResponse processDeletionOrAnonymization(PrivacyDeleteRequest body) {
        UserAccount user = requireCurrentAccount();
        requirePassword(user, body.password());
        if ("ANONYMIZED".equals(user.getAccountStatus())) {
            throw conflict("ACCOUNT_ALREADY_ANONYMIZED", "This account has already been anonymized.");
        }

        List<String> obligations = obligationQuery.outstandingObligations(user.getId());
        if (!obligations.isEmpty()) {
            throw conflict(
                    "ACCOUNT_HAS_OUTSTANDING_OBLIGATIONS",
                    "This request is blocked while these obligations remain: " + String.join(", ", obligations) + "."
            );
        }

        List<String> retained = personalDataQuery.retainedRecords(user.getId());
        if ("DELETION".equals(body.operation())) {
            return deleteAccount(user, retained);
        }
        return anonymizeAccount(user, retained);
    }

    @Transactional(readOnly = true)
    public List<PrivacyRequestResponse> currentRequests() {
        UserAccount user = requireCurrentAccount();
        return privacyRequestRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .map(request -> toResponse(request, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public PrivacyRequestResponse currentRequest(UUID requestId) {
        UserAccount user = requireCurrentAccount();
        PrivacyRequest request = privacyRequestRepository.findByIdAndUserId(requestId, user.getId())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "PRIVACY_REQUEST_NOT_FOUND",
                        "The privacy request could not be found."
                ));
        return toResponse(request, "EXPORT".equals(request.getRequestType()));
    }

    private PrivacyRequestResponse deleteAccount(UserAccount user, List<String> retained) {
        if (!retained.isEmpty()) {
            throw conflict(
                    "ACCOUNT_HAS_RETAINED_RECORDS",
                    "Deletion cannot remove records that must be retained: " + String.join(", ", retained)
                            + ". Request anonymization to remove eligible personal data while keeping those records."
            );
        }

        PrivacyRequest request = privacyRequestRepository.save(
                new PrivacyRequest(UUID.randomUUID(), user.getId(), "DELETION")
        );
        request.complete(
                "Eligible personal data and the account were deleted. No retained records required the account row to remain.",
                writeJson(List.of()),
                null
        );
        audit(user.getId(), "ACCOUNT_DELETED", "DELETION", "Account owner deleted an eligible account");
        personalDataQuery.deleteEligibleAccount(user.getId());
        return toResponse(request, false);
    }

    private PrivacyRequestResponse anonymizeAccount(UserAccount user, List<String> retained) {
        PrivacyRequest request = privacyRequestRepository.save(
                new PrivacyRequest(UUID.randomUUID(), user.getId(), "ANONYMIZATION")
        );
        String previous = user.getAccountStatus();
        personalDataQuery.anonymizeIdentityOwnedData(user.getId());
        user.anonymize();
        refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(user.getId()).forEach(RefreshToken::revoke);
        lifecycleEventRepository.save(new AccountLifecycleEvent(
                UUID.randomUUID(),
                user.getId(),
                previous,
                "ANONYMIZED",
                user.getId(),
                "Account owner requested anonymization"
        ));
        String outcome = retained.isEmpty()
                ? "Personal identifiers were anonymized. The account can no longer sign in."
                : "Personal identifiers were anonymized. These records were retained: " + String.join(", ", retained) + ".";
        request.complete(outcome, writeJson(retained), null);
        audit(user.getId(), "ACCOUNT_ANONYMIZED", previous, "Account owner requested anonymization");
        return toResponse(request, false);
    }

    private UserAccount requireCurrentAccount() {
        AuthenticatedUserSummary current = currentUserPort.requireCurrentUser();
        return userAccountRepository.findById(current.id())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.UNAUTHORIZED,
                        "UNAUTHENTICATED",
                        "Authentication is required."
                ));
    }

    private void requirePassword(UserAccount user, String password) {
        if (user.getPasswordHash() == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new DomainException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_CREDENTIALS",
                    "Invalid email or password."
            );
        }
    }

    private PrivacyRequestResponse toResponse(PrivacyRequest request, boolean includeExport) {
        return new PrivacyRequestResponse(
                request.getId(),
                request.getRequestType(),
                request.getStatus(),
                request.getOutcome(),
                readStringList(request.getRetainedRecords()),
                request.getCreatedAt(),
                request.getCompletedAt(),
                includeExport ? readJson(request.getExportPayload()) : null
        );
    }

    private void audit(UUID userId, String action, String newState, String reason) {
        auditTrailPort.record(userId, action, "USER", userId.toString(), null, newState, reason);
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new DomainException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "PRIVACY_SERIALIZATION_FAILED",
                    "The privacy request could not be recorded."
            );
        }
    }

    private List<String> readStringList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private JsonNode readJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private DomainException conflict(String code, String message) {
        return new DomainException(HttpStatus.CONFLICT, code, message);
    }
}
