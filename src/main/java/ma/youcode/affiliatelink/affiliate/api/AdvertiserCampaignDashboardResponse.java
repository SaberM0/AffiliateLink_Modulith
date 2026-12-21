package ma.youcode.affiliatelink.affiliate.api;

import java.math.BigDecimal;
import java.util.List;

public record AdvertiserCampaignDashboardResponse(
        Long campaignId,
        long billableClicks,
        long nonBillableClicks,
        long conversions,
        List<CommissionStatusDashboardResponse> commissionsByStatus,
        BigDecimal totalBudget,
        BigDecimal committedBudget,
        List<RejectedCommissionDashboardResponse> rejectedCommissions
) {
}
