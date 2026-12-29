package com.artcenter.exhibition.application;

import java.time.Instant;
import java.util.UUID;

public record ExhibitionSearchResult(UUID id, String title, String description, String format,
                                     Instant createdAt, Instant updatedAt) { }
