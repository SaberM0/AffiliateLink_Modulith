package ma.youcode.affiliatelink.affiliate.api;

import java.math.BigDecimal;

public record CommissionStatusDashboardResponse(
        CommissionStatus status,
        long count,
        BigDecimal amount
) {
}
