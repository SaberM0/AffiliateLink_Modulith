package ma.youcode.affiliatelink.affiliate.api;

import java.math.BigDecimal;
import java.util.UUID;

public record RejectedCommissionDashboardResponse(
        UUID commissionId,
        BigDecimal amount,
        String motif
) {
}
