package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import ma.youcode.affiliatelink.affiliate.api.AdvertiserCampaignDashboardResponse;
import ma.youcode.affiliatelink.affiliate.api.CommissionStatusDashboardResponse;
import ma.youcode.affiliatelink.affiliate.api.PublisherParticipationDashboardResponse;
import ma.youcode.affiliatelink.affiliate.api.RejectedCommissionDashboardResponse;
import ma.youcode.affiliatelink.affiliate.internal.application.DashboardService;
import ma.youcode.affiliatelink.common.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/participations")
    @PreAuthorize("hasRole('PUBLISHER')")
    public Page<PublisherParticipationDashboardResponse> getPublisherDashboard(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return dashboardService.getPublisherParticipations(currentUser.profileId(), pageable)
                .map(DashboardController::toPublisherResponse);
    }

    @GetMapping("/campaigns")
    @PreAuthorize("hasRole('ADVERTISER')")
    public Page<AdvertiserCampaignDashboardResponse> getAdvertiserDashboard(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return dashboardService.getAdvertiserCampaigns(currentUser.profileId(), pageable)
                .map(DashboardController::toAdvertiserResponse);
    }

    @GetMapping("/campaigns/{campaignId}")
    @PreAuthorize("hasRole('ADVERTISER')")
    public AdvertiserCampaignDashboardResponse getAdvertiserCampaignDashboard(
            @PathVariable Long campaignId,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return toAdvertiserResponse(dashboardService.getAdvertiserCampaign(currentUser.profileId(), campaignId));
    }

    private static PublisherParticipationDashboardResponse toPublisherResponse(
            DashboardService.PublisherParticipation participation) {
        return new PublisherParticipationDashboardResponse(
                participation.participationId(),
                participation.campaignId(),
                participation.billableClicks(),
                participation.nonBillableClicks(),
                participation.conversions(),
                participation.commissionsByStatus().stream()
                        .map(total -> new CommissionStatusDashboardResponse(
                                total.status(), total.count(), total.amount()))
                        .toList(),
                participation.rejectedCommissions().stream()
                        .map(rejected -> new RejectedCommissionDashboardResponse(
                                rejected.commissionId(), rejected.amount(), rejected.reason()))
                        .toList()
        );
    }

    private static AdvertiserCampaignDashboardResponse toAdvertiserResponse(
            DashboardService.AdvertiserCampaign campaign) {
        return new AdvertiserCampaignDashboardResponse(
                campaign.campaignId(),
                campaign.billableClicks(),
                campaign.nonBillableClicks(),
                campaign.conversions(),
                campaign.commissionsByStatus().stream()
                        .map(total -> new CommissionStatusDashboardResponse(
                                total.status(), total.count(), total.amount()))
                        .toList(),
                campaign.totalBudget(),
                campaign.committedBudget(),
                campaign.rejectedCommissions().stream()
                        .map(rejected -> new RejectedCommissionDashboardResponse(
                                rejected.commissionId(), rejected.amount(), rejected.reason()))
                        .toList()
        );
    }
}
