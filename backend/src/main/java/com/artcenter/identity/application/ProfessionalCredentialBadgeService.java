package com.artcenter.identity.application;

import com.artcenter.identity.api.ProfessionalCredentialBadgeResponse;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.CuratorApplicationRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import java.util.*;

@Service
public class ProfessionalCredentialBadgeService {
    private static final String ACTIVE="ACTIVE";
    private final UserAccountRepository accounts;
    private final UserRoleRepository roles;
    private final ArtistApplicationRepository artistApplications;
    private final CuratorApplicationRepository curatorApplications;
    public ProfessionalCredentialBadgeService(UserAccountRepository accounts,UserRoleRepository roles,
            ArtistApplicationRepository artistApplications,CuratorApplicationRepository curatorApplications) {
        this.accounts=accounts; this.roles=roles; this.artistApplications=artistApplications; this.curatorApplications=curatorApplications;
    }
    @Transactional(readOnly=true) public List<ProfessionalCredentialBadgeResponse> forUser(UUID userId) {
        var account=accounts.findById(userId).orElseThrow(()->new DomainException(HttpStatus.NOT_FOUND,
                "USER_NOT_FOUND","User was not found."));
        if(!ACTIVE.equalsIgnoreCase(account.getAccountStatus())||!account.isEmailVerified()||!account.isPhoneVerified()) return List.of();
        List<ProfessionalCredentialBadgeResponse> badges=new ArrayList<>();
        if(hasActiveRole(userId,"ARTIST")&&artistApplications.findTopByApplicantIdOrderBySubmittedAtDesc(userId)
                .map(a->a.getStatus()==ApplicationStatus.APPROVED).orElse(false))
            badges.add(badge("ARTIST","Verified Artist","APPROVED"));
        if(hasActiveRole(userId,"CURATOR")&&curatorApplications.findTopByApplicantIdOrderBySubmittedAtDesc(userId)
                .map(a->a.getStatus()==ApplicationStatus.APPROVED).orElse(false))
            badges.add(badge("CURATOR","Authorized Curator","APPROVED"));
        return List.copyOf(badges);
    }
    private boolean hasActiveRole(UUID userId,String role) { return roles.findByUserIdAndRoleType(userId,role)
            .map(r->ACTIVE.equalsIgnoreCase(r.getAuthorizationState())).orElse(false); }
    private ProfessionalCredentialBadgeResponse badge(String category,String label,String status) {
        return new ProfessionalCredentialBadgeResponse(category,label,status,ProfessionalCredentialBadgeResponse.SCOPE);
    }
}
