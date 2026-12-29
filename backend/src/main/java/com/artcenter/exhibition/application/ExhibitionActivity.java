package com.artcenter.exhibition.application;

import java.time.Instant;
import java.util.UUID;

public record ExhibitionActivity(String activityType, String organizerType, UUID organizerId,
                                 UUID exhibitionId, String title, Instant occurredAt) { }
