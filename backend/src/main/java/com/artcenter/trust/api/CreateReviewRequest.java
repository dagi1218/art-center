package com.artcenter.trust.api;
import jakarta.validation.constraints.*;
import java.util.UUID;
public record CreateReviewRequest(@NotNull UUID transactionId, @Min(1) @Max(5) int rating, @Size(max=1000) String comment) { }
