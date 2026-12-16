package ma.youcode.affiliatelink.affiliate.api;

import java.util.List;
import java.util.UUID;

public record PublisherParticipationDashboardResponse(
        UUID participationId,
        Long campaignId,
        long billableClicks,
        long nonBillableClicks,
        long conversions,
        List<CommissionStatusDashboardResponse> commissionsByStatus,
        List<RejectedCommissionDashboardResponse> rejectedCommissions
) {
}
