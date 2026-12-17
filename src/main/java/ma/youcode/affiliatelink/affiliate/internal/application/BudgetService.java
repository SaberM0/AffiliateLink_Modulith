package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.common.event.BudgetExhausted;
import ma.youcode.affiliatelink.offer.CampaignDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;

/**
 * Service gérant la réservation atomique sous verrou et la libération du budget des campagnes.
 */
@Service
@Transactional
public class BudgetService {

    private final CampaignBudgetRepository campaignBudgetRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Autowired
    public BudgetService(CampaignBudgetRepository campaignBudgetRepository,
                         ApplicationEventPublisher eventPublisher) {
        this(campaignBudgetRepository, eventPublisher, Clock.systemUTC());
    }

    BudgetService(CampaignBudgetRepository campaignBudgetRepository,
                  ApplicationEventPublisher eventPublisher,
                  Clock clock) {
        this.campaignBudgetRepository = campaignBudgetRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    public void reserveForPostback(CampaignDto campaign, BigDecimal amount) {
        Instant now = Instant.now(clock);
        CampaignBudget budget = lockOrCreateBudget(campaign, now);
        if (!budget.hasEnoughFor(amount)) {
            throw new ParticipationException(
                    HttpStatus.CONFLICT,
                    "BUDGET_INSUFFICIENT",
                    "Le budget de la campagne est insuffisant ou épuisé."
            );
        }

        deductAndCheckExhaustion(campaign, budget, amount, now);
    }

    public boolean tryReserveForClick(CampaignDto campaign, BigDecimal amount) {
        Instant now = Instant.now(clock);
        CampaignBudget budget = lockOrCreateBudget(campaign, now);
        if (!budget.hasEnoughFor(amount)) {
            if (!budget.isExhausted() && budget.isExhaustedForMinimumCost(minimumNextCost(campaign))) {
                budget.markExhausted(now);
                campaignBudgetRepository.save(budget);
                eventPublisher.publishEvent(new BudgetExhausted(campaign.id()));
            }
            return false;
        }

        deductAndCheckExhaustion(campaign, budget, amount, now);
        return true;
    }

    public void release(Long campaignId, BigDecimal amount) {
        CampaignBudget budget = campaignBudgetRepository.findByCampaignIdForUpdate(campaignId)
                .orElseThrow(() -> new ParticipationException(
                        HttpStatus.NOT_FOUND,
                        "CAMPAIGN_BUDGET_NOT_FOUND",
                        "Le suivi budgétaire de la campagne est introuvable."
                ));
        budget.release(amount, Instant.now(clock));
        campaignBudgetRepository.save(budget);
    }

    public boolean isExhaustedForUpdate(Long campaignId) {
        return campaignBudgetRepository.findByCampaignIdForUpdate(campaignId)
                .orElseThrow(() -> new ParticipationException(
                        HttpStatus.NOT_FOUND,
                        "CAMPAIGN_BUDGET_NOT_FOUND",
                        "Le suivi budgétaire de la campagne est introuvable."
                ))
                .isExhausted();
    }

    private void deductAndCheckExhaustion(CampaignDto campaign,
                                          CampaignBudget budget,
                                          BigDecimal amount,
                                          Instant now) {
        budget.reserve(amount, now);
        if (!budget.isExhausted() && budget.isExhaustedForMinimumCost(minimumNextCost(campaign))) {
            budget.markExhausted(now);
            eventPublisher.publishEvent(new BudgetExhausted(campaign.id()));
        }
        campaignBudgetRepository.save(budget);
    }

    private CampaignBudget lockOrCreateBudget(CampaignDto campaign, Instant now) {
        campaignBudgetRepository.insertIfAbsent(campaign.id(), campaign.budget(), now);
        return campaignBudgetRepository.findByCampaignIdForUpdate(campaign.id())
                .orElseThrow(() -> new ParticipationException(
                        HttpStatus.NOT_FOUND,
                        "CAMPAIGN_BUDGET_NOT_FOUND",
                        "Le suivi budgétaire de la campagne est introuvable."
                ));
    }

    private static BigDecimal minimumNextCost(CampaignDto campaign) {
        return campaign.isCpaPercent() ? BigDecimal.ZERO : campaign.payoutValue();
    }
}
