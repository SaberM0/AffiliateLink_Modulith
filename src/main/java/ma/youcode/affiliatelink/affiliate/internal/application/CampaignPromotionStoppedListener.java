package ma.youcode.affiliatelink.affiliate.internal.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import ma.youcode.affiliatelink.offer.api.CampaignPromotionStopped;

@Component
public class CampaignPromotionStoppedListener {

    private final ParticipationService participationService;

    public CampaignPromotionStoppedListener(ParticipationService participationService) {
        this.participationService = participationService;
    }

    @ApplicationModuleListener
    public void onCampaignPromotionStopped(CampaignPromotionStopped event) {
        participationService.disableActiveForCampaign(event.campaignId());
    }
}
