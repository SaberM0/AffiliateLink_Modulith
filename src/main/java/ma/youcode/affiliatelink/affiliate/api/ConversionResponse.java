package ma.youcode.affiliatelink.affiliate.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Réponse retournée lors de la déclaration d'une conversion par postback.
 */
public record ConversionResponse(
        UUID conversionId,
        UUID clickId,
        Long campaignId,
        UUID participationId,
        String orderId,
        ConversionType type,
        Instant createdAt
) {
}
