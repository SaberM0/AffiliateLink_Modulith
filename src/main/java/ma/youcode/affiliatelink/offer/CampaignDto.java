package ma.youcode.affiliatelink.offer;

import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO exposé par l'API publique du module offer.
 */
public record CampaignDto(
        Long id,
        Long offreId,
        String name,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal budget,
        PayoutModel payoutModel,
        BigDecimal payoutValue,
        CampaignStatus status,
        Long advertiserId,
        String destinationUrl
) {
    public boolean isActive() {
        return status == CampaignStatus.ACTIVE;
    }

    public boolean isCpc() {
        return payoutModel == PayoutModel.CPC;
    }

    public boolean isCpl() {
        return payoutModel == PayoutModel.CPL;
    }

    public boolean isCpaFixed() {
        return payoutModel == PayoutModel.CPA_FIXED;
    }

    public boolean isCpaPercent() {
        return payoutModel == PayoutModel.CPA_PERCENT;
    }
}
