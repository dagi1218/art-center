package com.artcenter.sales.api;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
public record RecordPurchaseAgreementRequest(@NotNull UUID artworkId, @NotNull UUID buyerId, @NotBlank @Size(max=500) String terms) { }
