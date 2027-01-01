package com.artcenter.sales.api;

import java.util.List;

public record CommissionDetailResponse(
        CommissionResponse commission,
        List<CommissionHistoryResponse> history
) {
}