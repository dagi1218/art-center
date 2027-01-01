package com.artcenter.trust.api;

import com.artcenter.trust.application.ReportService;
import com.artcenter.trust.domain.Report;
import com.artcenter.trust.domain.ReportCategory;
import com.artcenter.trust.domain.ReportTargetType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ReportControllerTest {

    private ReportService reportService;
    private MockMvc mockMvc;

    private UUID targetId;

    @BeforeEach
    void setUp() {
        reportService = mock(ReportService.class);

        mockMvc = MockMvcBuilders
                .standaloneSetup(new ReportController(reportService))
                .build();

        targetId = UUID.randomUUID();
    }

    @Test
    void submitReportShouldReturn201AndReportResponse() throws Exception {
        Report report = new Report(
                UUID.randomUUID(),
                ReportTargetType.ARTWORK,
                targetId,
                ReportCategory.SPAM,
                "This artwork appears to be spam."
        );

        when(reportService.submitReport(
                ReportTargetType.ARTWORK,
                targetId,
                ReportCategory.SPAM,
                "This artwork appears to be spam."
        )).thenReturn(report);

        String request = """
                {
                    "targetType": "ARTWORK",
                    "targetId": "%s",
                    "category": "SPAM",
                    "explanation": "This artwork appears to be spam."
                }
                """.formatted(targetId);

        mockMvc.perform(post("/api/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(report.getId().toString()))
                .andExpect(jsonPath("$.targetType").value("ARTWORK"))
                .andExpect(jsonPath("$.targetId").value(targetId.toString()))
                .andExpect(jsonPath("$.category").value("SPAM"))
                .andExpect(jsonPath("$.status").value("PENDING"));

        verify(reportService).submitReport(
                ReportTargetType.ARTWORK,
                targetId,
                ReportCategory.SPAM,
                "This artwork appears to be spam."
        );
    }

    @Test
    void submitReportShouldRejectMissingExplanation() throws Exception {
        String request = """
                {
                    "targetType": "ARTWORK",
                    "targetId": "%s",
                    "category": "SPAM"
                }
                """.formatted(targetId);

        mockMvc.perform(post("/api/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(reportService);
    }

    @Test
    void submitReportShouldRejectInvalidCategory() throws Exception {
        String request = """
                {
                    "targetType": "ARTWORK",
                    "targetId": "%s",
                    "category": "INVALID_CATEGORY",
                    "explanation": "This content is inappropriate."
                }
                """.formatted(targetId);

        mockMvc.perform(post("/api/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(reportService);
    }

    @Test
    void submitReportShouldRejectMissingTargetId() throws Exception {
        String request = """
                {
                    "targetType": "ARTWORK",
                    "category": "SPAM",
                    "explanation": "This content is spam."
                }
                """;

        mockMvc.perform(post("/api/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(reportService);
    }
}