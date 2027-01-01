package com.artcenter.sales.api;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
public record ReserveArtworkRequest(@NotNull UUID buyerId, @NotBlank @Size(max=500) String reason) { }
