package com.artcenter.identity.application;

import com.artcenter.identity.domain.*;
import com.artcenter.identity.infrastructure.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProfessionalCredentialBadgeServiceTest {
    @Mock UserAccountRepository accounts;
    @Mock UserRoleRepository roles;
    @Mock ArtistApplicationRepository artistApplications;
    @Mock CuratorApplicationRepository curatorApplications;
    @InjectMocks ProfessionalCredentialBadgeService service;

    @Test void returnsDistinctBadgesOnlyForActiveApprovedCredentials() {
        UUID id=UUID.randomUUID();
        when(accounts.findById(id)).thenReturn(Optional.of(new UserAccount(id,"person@example.com",null,"A","B",true,true,"ACTIVE")));
        when(roles.findByUserIdAndRoleType(id,"ARTIST")).thenReturn(Optional.of(new UserRole(UUID.randomUUID(),id,"ARTIST","ACTIVE")));
        when(roles.findByUserIdAndRoleType(id,"CURATOR")).thenReturn(Optional.of(new UserRole(UUID.randomUUID(),id,"CURATOR","ACTIVE")));
        ArtistApplication artist=new ArtistApplication(UUID.randomUUID(),id,"A B","Addis","Oil","https://a.example",
                List.of(),"Bio",true,null); artist.approve(UUID.randomUUID(),"Approved");
        CuratorApplication curator=mock(CuratorApplication.class); when(curator.getStatus()).thenReturn(ApplicationStatus.APPROVED);
        when(artistApplications.findTopByApplicantIdOrderBySubmittedAtDesc(id)).thenReturn(Optional.of(artist));
        when(curatorApplications.findTopByApplicantIdOrderBySubmittedAtDesc(id)).thenReturn(Optional.of(curator));
        var badges=service.forUser(id);
        assertThat(badges).extracting("category").containsExactly("ARTIST","CURATOR");
        assertThat(badges).allSatisfy(b->assertThat(b.scope()).contains("does not verify artwork authenticity"));
    }
    @Test void suspendedRoleAndRejectedLatestApplicationHideBadges() {
        UUID id=UUID.randomUUID();
        when(accounts.findById(id)).thenReturn(Optional.of(new UserAccount(id,"person@example.com",null,"A","B",true,true,"ACTIVE")));
        when(roles.findByUserIdAndRoleType(id,"ARTIST")).thenReturn(Optional.of(new UserRole(UUID.randomUUID(),id,"ARTIST","SUSPENDED")));
        when(roles.findByUserIdAndRoleType(id,"CURATOR")).thenReturn(Optional.of(new UserRole(UUID.randomUUID(),id,"CURATOR","ACTIVE")));
        CuratorApplication rejected=mock(CuratorApplication.class); when(rejected.getStatus()).thenReturn(ApplicationStatus.REJECTED);
        when(curatorApplications.findTopByApplicantIdOrderBySubmittedAtDesc(id)).thenReturn(Optional.of(rejected));
        assertThat(service.forUser(id)).isEmpty();
    }
    @Test void inactiveAccountHasNoProfessionalBadges() {
        UUID id=UUID.randomUUID();
        when(accounts.findById(id)).thenReturn(Optional.of(new UserAccount(id,"person@example.com",null,"A","B",true,true,"SUSPENDED")));
        assertThat(service.forUser(id)).isEmpty();
        verifyNoInteractions(roles,artistApplications,curatorApplications);
    }
}
