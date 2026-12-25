package com.artcenter.identity.application;

import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArtistDisplayNameAdapterTest {

    @Mock
    private ArtistProfileRepository profileRepository;

    @Mock
    private ArtistApplicationRepository applicationRepository;

    @InjectMocks
    private ArtistDisplayNameAdapter adapter;

    @Test
    void profileDisplayNameTakesPrecedenceOverApprovedApplication() {
        UUID userId = UUID.randomUUID();
        ArtistProfile profile = mock(ArtistProfile.class);
        when(profile.getDisplayName()).thenReturn("Selam T. Studio");
        when(profileRepository.findById(userId)).thenReturn(Optional.of(profile));

        assertThat(adapter.findApprovedDisplayName(userId)).contains("Selam T. Studio");
    }

    @Test
    void approvedApplicationReturnsDisplayName() {
        UUID userId = UUID.randomUUID();
        ArtistApplication approved = mock(ArtistApplication.class);
        when(approved.getDisplayName()).thenReturn("Selamawit Tadesse");
        when(applicationRepository.findByApplicantIdAndStatus(userId, ApplicationStatus.APPROVED))
                .thenReturn(Optional.of(approved));

        assertThat(adapter.findApprovedDisplayName(userId)).contains("Selamawit Tadesse");
    }

    @Test
    void lookupAlwaysUsesApprovedStatus() {
        UUID userId = UUID.randomUUID();
        when(applicationRepository.findByApplicantIdAndStatus(userId, ApplicationStatus.APPROVED))
                .thenReturn(Optional.empty());

        adapter.findApprovedDisplayName(userId);

        verify(applicationRepository)
                .findByApplicantIdAndStatus(userId, ApplicationStatus.APPROVED);
    }

    @Test
    void pendingOrRejectedApplicationReturnsEmpty() {
        UUID userId = UUID.randomUUID();
        when(applicationRepository.findByApplicantIdAndStatus(userId, ApplicationStatus.APPROVED))
                .thenReturn(Optional.empty());

        assertThat(adapter.findApprovedDisplayName(userId)).isEmpty();
    }

    @Test
    void approvedApplicationWithNullDisplayNameReturnsEmpty() {
        UUID userId = UUID.randomUUID();
        ArtistApplication approved = mock(ArtistApplication.class);
        when(approved.getDisplayName()).thenReturn(null);
        when(applicationRepository.findByApplicantIdAndStatus(userId, ApplicationStatus.APPROVED))
                .thenReturn(Optional.of(approved));

        assertThat(adapter.findApprovedDisplayName(userId)).isEmpty();
    }
}
