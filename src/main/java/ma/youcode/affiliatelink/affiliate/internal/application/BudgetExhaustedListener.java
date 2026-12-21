package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.common.event.BudgetExhausted;
import ma.youcode.affiliatelink.offer.OfferApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
public class BudgetExhaustedListener {

    private static final Logger log = LoggerFactory.getLogger(BudgetExhaustedListener.class);

    private final OfferApi offerApi;
    private final BudgetService budgetService;

    public BudgetExhaustedListener(OfferApi offerApi, BudgetService budgetService) {
        this.offerApi = offerApi;
        this.budgetService = budgetService;
    }

    @ApplicationModuleListener
    public void onBudgetExhausted(BudgetExhausted event) {
        var campaign = offerApi.lockCampaignForUpdate(event.campaignId());
        if (campaign.isEmpty() || !campaign.get().isActive()) {
            return;
        }

        if (!budgetService.isExhaustedForUpdate(event.campaignId())) {
            log.info("Événement BudgetExhausted obsolète ignoré pour la campagne {}", event.campaignId());
            return;
        }

        offerApi.pauseCampaignForBudgetExhaustion(event.campaignId());
    }
}
