
package com.artcenter.sales.api;

import com.artcenter.communication.api.ConversationSummary;
import com.artcenter.sales.application.ArtworkInquiryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inquiries")
@Tag(
        name = "Artwork Inquiries",
        description = "General and artwork-specific inquiries between buyers and artists."
)
public class ArtworkInquiryController {

    private final ArtworkInquiryService artworkInquiryService;

    public ArtworkInquiryController(ArtworkInquiryService artworkInquiryService) {
        this.artworkInquiryService = artworkInquiryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Submit an inquiry to an artist (FR-COM-001)",
            description = "Allows an authenticated buyer to send a general or artwork-specific inquiry. " +
                    "The inquiry starts or reuses a conversation and does not reserve or purchase artwork."
    )
    public ConversationSummary submitInquiry(
            @Valid @RequestBody ArtworkInquiryRequest request
    ) {
        return artworkInquiryService.submitInquiry(request);
    }
}
