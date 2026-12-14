package ma.youcode.affiliatelink.affiliate.api;

import java.util.UUID;

public record ParticipationResponse(
        UUID participationId,
        String affiliateCode,
        String affiliateUrl
) {}
