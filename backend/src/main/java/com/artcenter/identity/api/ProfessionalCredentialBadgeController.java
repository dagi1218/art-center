package com.artcenter.identity.api;
import com.artcenter.identity.application.ProfessionalCredentialBadgeService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;
@RestController @RequestMapping("/api/v1/users")
public class ProfessionalCredentialBadgeController {
    private final ProfessionalCredentialBadgeService badges;
    public ProfessionalCredentialBadgeController(ProfessionalCredentialBadgeService badges){this.badges=badges;}
    @GetMapping("/{userId}/badges")
    @Operation(summary="List currently valid professional credential badges (FR-REV-003)")
    public List<ProfessionalCredentialBadgeResponse> getBadges(@PathVariable UUID userId){return badges.forUser(userId);}
}
