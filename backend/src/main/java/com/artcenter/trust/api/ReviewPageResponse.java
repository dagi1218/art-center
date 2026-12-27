package com.artcenter.trust.api;
import org.springframework.data.domain.Page;
import java.util.List;
public record ReviewPageResponse(List<ReviewResponse> items,int page,int size,long totalElements,int totalPages) {
    public static ReviewPageResponse from(Page<ReviewResponse> page) { return new ReviewPageResponse(
            page.getContent(),page.getNumber(),page.getSize(),page.getTotalElements(),page.getTotalPages()); }
}
