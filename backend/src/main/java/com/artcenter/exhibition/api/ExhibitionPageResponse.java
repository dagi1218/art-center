package com.artcenter.exhibition.api;

import java.util.List;

public record ExhibitionPageResponse(List<ExhibitionResponse> items, int page, int size,
                                    long totalElements, int totalPages) { }
