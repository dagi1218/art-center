package com.artcenter.sales.api;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
public record ReleaseReservationRequest(@NotBlank @Pattern(regexp="CANCELLED|FAILED|COMPLETED") String outcome, @NotBlank @Size(max=500) String reason) { }
