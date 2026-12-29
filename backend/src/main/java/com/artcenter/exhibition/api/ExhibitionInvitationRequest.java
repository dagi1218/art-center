package com.artcenter.exhibition.api;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ExhibitionInvitationRequest(@NotNull UUID artistId) { }
