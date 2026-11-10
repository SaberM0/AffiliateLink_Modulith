package ma.youcode.affiliatelink.offer.dto.response;

import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO de sortie sous forme de Record représentant une campagne.
 */
public record CampaignResponse(
        Long id,
        Long offreId,
        String name,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal budget,
        PayoutModel payoutModel,
        BigDecimal payoutValue,
        CampaignStatus status
) {}
