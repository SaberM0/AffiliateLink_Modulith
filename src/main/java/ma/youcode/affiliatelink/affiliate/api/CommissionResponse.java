package ma.youcode.affiliatelink.affiliate.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CommissionResponse(
        UUID commissionId,
        Long campaignId,
        Long advertiserId,
        Long publisherId,
        BigDecimal amount,
        CommissionStatus status,
        String motif,
        Instant createdAt,
        Instant decidedAt
) {
}
