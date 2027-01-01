package com.artcenter.identity.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.identity.application.InstitutionService;
import com.artcenter.identity.api.InstitutionRepresentativeResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InstitutionController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class InstitutionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InstitutionService institutionService;

    private static final String VALID_JSON = """
            {
              "name": "Entoto Contemporary Space",
              "institutionType": "GALLERY",
              "location": "Addis Ababa, Ethiopia",
              "description": "Independent contemporary art gallery supporting regional exhibitions and residences.",
              "websiteUrl": "https://entoto.example.com"
            }
            """;

    private InstitutionProfileResponse sampleProfile(UUID id, boolean canManage) {
        return new InstitutionProfileResponse(
                id,
                "Entoto Contemporary Space",
                "GALLERY",
                "Addis Ababa, Ethiopia",
                "Independent contemporary art gallery supporting regional exhibitions and residences.",
                "https://entoto.example.com",
                "UNVERIFIED",
                false,
                List.of(),
                canManage,
                false,
                UUID.randomUUID(),
                Instant.now(),
                Instant.now()
        );
    }

    @Test
    void unauthenticatedCreateAndMineEndpointsReturn401ApiError() throws Exception {
        mockMvc.perform(post("/api/v1/institutions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/institutions/mine"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void publicInstitutionLookupAndListWorkWithoutAuthentication() throws Exception {
        UUID institutionId = UUID.randomUUID();
        InstitutionProfileResponse profile = sampleProfile(institutionId, false);
        when(institutionService.listInstitutions(null)).thenReturn(List.of(profile));
        when(institutionService.getInstitution(institutionId)).thenReturn(profile);

        mockMvc.perform(get("/api/v1/institutions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(institutionId.toString()))
                .andExpect(jsonPath("$[0].verificationStatus").value("UNVERIFIED"))
                .andExpect(jsonPath("$[0].verifiedPrivilegesEnabled").value(false));

        mockMvc.perform(get("/api/v1/institutions/" + institutionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Entoto Contemporary Space"))
                .andExpect(jsonPath("$.verificationStatus").value("UNVERIFIED"));
    }

    @Test
    @WithMockUser(username = "rep@example.com")
    void authenticatedCreateAndUpdateReturnUnverifiedInstitutionProfile() throws Exception {
        UUID institutionId = UUID.randomUUID();
        InstitutionProfileResponse profile = sampleProfile(institutionId, true);
        when(institutionService.createInstitution(any())).thenReturn(profile);
        when(institutionService.updateInstitution(eq(institutionId), any())).thenReturn(profile);

        mockMvc.perform(post("/api/v1/institutions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(institutionId.toString()))
                .andExpect(jsonPath("$.verificationStatus").value("UNVERIFIED"))
                .andExpect(jsonPath("$.verifiedPrivilegesEnabled").value(false));

        mockMvc.perform(patch("/api/v1/institutions/" + institutionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canManage").value(true));
    }

    @Test
    @WithMockUser(username = "rep@example.com")
    void invalidPayloadReturns400WithFieldErrors() throws Exception {
        String invalidJson = """
                {
                  "name": "A",
                  "location": "",
                  "description": "Too short"
                }
                """;

        mockMvc.perform(post("/api/v1/institutions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.location").exists())
                .andExpect(jsonPath("$.fieldErrors.description").exists());
    }

    @Test
    @WithMockUser(username = "outsider@example.com")
    void unauthorizedUpdateReturns403Forbidden() throws Exception {
        UUID institutionId = UUID.randomUUID();
        when(institutionService.updateInstitution(eq(institutionId), any()))
                .thenThrow(new DomainException(
                        HttpStatus.FORBIDDEN,
                        "INSTITUTION_FORBIDDEN",
                        "Only an authorized representative for this institution can update its profile."
                ));

        mockMvc.perform(patch("/api/v1/institutions/" + institutionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSTITUTION_FORBIDDEN"));
    }

    @Test
    @WithMockUser(username = "manager@example.com", roles = "INSTITUTION_REP")
    void representativeEndpointsReturnCurrentPermissionRecords() throws Exception {
        UUID institutionId = UUID.randomUUID();
        UUID representativeId = UUID.randomUUID();
        InstitutionRepresentativeResponse representative = new InstitutionRepresentativeResponse(
                institutionId, representativeId, "CURATOR_DELEGATE", "ACTIVE", UUID.randomUUID(), Instant.now());
        when(institutionService.setRepresentative(eq(institutionId), any())).thenReturn(representative);
        when(institutionService.listRepresentatives(institutionId)).thenReturn(List.of(representative));

        mockMvc.perform(post("/api/v1/institutions/" + institutionId + "/representatives")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + representativeId
                                + "\",\"permissionScope\":\"CURATOR_DELEGATE\",\"status\":\"ACTIVE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(representativeId.toString()))
                .andExpect(jsonPath("$.permissionScope").value("CURATOR_DELEGATE"));

        mockMvc.perform(get("/api/v1/institutions/" + institutionId + "/representatives"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value(representativeId.toString()))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    @WithMockUser(username = "viewer@example.com", roles = "INSTITUTION_REP")
    void representativePermissionDenialMapsTo403() throws Exception {
        UUID institutionId = UUID.randomUUID();
        when(institutionService.setRepresentative(eq(institutionId), any()))
                .thenThrow(new DomainException(HttpStatus.FORBIDDEN, "INSTITUTION_FORBIDDEN",
                        "Only an active institution manager can change representative permissions."));

        mockMvc.perform(post("/api/v1/institutions/" + institutionId + "/representatives")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + UUID.randomUUID()
                                + "\",\"permissionScope\":\"VIEWER\",\"status\":\"ACTIVE\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSTITUTION_FORBIDDEN"));
    }
}
