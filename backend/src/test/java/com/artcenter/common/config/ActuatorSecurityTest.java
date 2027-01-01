package com.artcenter.common.config;

import com.artcenter.common.api.HealthController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = HealthController.class)
@Import({SecurityConfig.class, TestActuatorEndpoints.class})
class ActuatorSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void dependencyHealthShouldRequireAuthenticationAndIncludeCorrelationId()
            throws Exception {

        String correlationId = "auth-failure-123";

        mockMvc.perform(get("/actuator/health/dependencies")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                        CorrelationIdFilter.HEADER_NAME,
                        correlationId
                ))
                .andExpect(jsonPath("$.correlationId").value(correlationId));
    }

    @Test
    void dependencyHealthShouldRejectAuthenticatedNonAdmin() throws Exception {
        mockMvc.perform(get("/actuator/health/dependencies")
                        .with(user("regular-user").roles("ARTIST")))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void dependencyHealthShouldAllowAdmin() throws Exception {
        mockMvc.perform(get("/actuator/health/dependencies"))
                .andExpect(status().isOk());
    }

    @Test
    void readinessShouldBePublic() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk());
    }

    @Test
    void livenessShouldBePublic() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk());
    }
}