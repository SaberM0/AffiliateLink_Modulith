package ma.youcode.affiliatelink.offer.entity;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests unitaires des règles métier et des transitions de statut des campagnes.
 *
 * Spécifications du brief :
 * - Créée en DRAFT.
 * - Transitions autorisées :
 *     * DRAFT -> ACTIVE
 *     * ACTIVE -> PAUSED, ENDED
 *     * PAUSED -> ACTIVE, ENDED
 *     * ENDED -> aucune
 * - Une campagne dont la date de fin est dépassée ne peut pas être activée.
 * - Budget strictement positif.
 * - Date de fin postérieure à la date de début.
 */
class CampaignStatusTransitionTest {

    private Campaign createValidCampaign(LocalDate start, LocalDate end) {
        Offre offre = new Offre(1L, "Offre Test", "Desc", "https://landing.com", Niche.TECH);
        return new Campaign(
                offre,
                "Campagne Black Friday",
                start,
                end,
                new BigDecimal("1000.00"),
                PayoutModel.CPC,
                new BigDecimal("0.50")
        );
    }

    @Test
    @DisplayName("Statut initial : une campagne doit être créée en DRAFT")
    void shouldInitializeWithDraftStatus() {
        Campaign campaign = createValidCampaign(LocalDate.now(), LocalDate.now().plusDays(30));
        assertEquals(CampaignStatus.DRAFT, campaign.getStatus());
    }

    @Test
    @DisplayName("Transition autorisée : DRAFT vers ACTIVE")
    void shouldAllowDraftToActive() {
        Campaign campaign = createValidCampaign(LocalDate.now(), LocalDate.now().plusDays(30));
        campaign.changeStatus(CampaignStatus.ACTIVE);
        assertEquals(CampaignStatus.ACTIVE, campaign.getStatus());
    }

    @Test
    @DisplayName("Transition autorisée : ACTIVE vers PAUSED")
    void shouldAllowActiveToPaused() {
        Campaign campaign = createValidCampaign(LocalDate.now(), LocalDate.now().plusDays(30));
        campaign.changeStatus(CampaignStatus.ACTIVE);
        campaign.changeStatus(CampaignStatus.PAUSED);
        assertEquals(CampaignStatus.PAUSED, campaign.getStatus());
    }

    @Test
    @DisplayName("Transition autorisée : ACTIVE vers ENDED")
    void shouldAllowActiveToEnded() {
        Campaign campaign = createValidCampaign(LocalDate.now(), LocalDate.now().plusDays(30));
        campaign.changeStatus(CampaignStatus.ACTIVE);
        campaign.changeStatus(CampaignStatus.ENDED);
        assertEquals(CampaignStatus.ENDED, campaign.getStatus());
    }

    @Test
    @DisplayName("Transition autorisée : PAUSED vers ACTIVE")
    void shouldAllowPausedToActive() {
        Campaign campaign = createValidCampaign(LocalDate.now(), LocalDate.now().plusDays(30));
        campaign.changeStatus(CampaignStatus.ACTIVE);
        campaign.changeStatus(CampaignStatus.PAUSED);
        campaign.changeStatus(CampaignStatus.ACTIVE);
        assertEquals(CampaignStatus.ACTIVE, campaign.getStatus());
    }

    @Test
    @DisplayName("Transition autorisée : PAUSED vers ENDED")
    void shouldAllowPausedToEnded() {
        Campaign campaign = createValidCampaign(LocalDate.now(), LocalDate.now().plusDays(30));
        campaign.changeStatus(CampaignStatus.ACTIVE);
        campaign.changeStatus(CampaignStatus.PAUSED);
        campaign.changeStatus(CampaignStatus.ENDED);
        assertEquals(CampaignStatus.ENDED, campaign.getStatus());
    }

    @Test
    @DisplayName("Transition interdite : DRAFT vers ENDED lève IllegalStatusTransitionException")
    void shouldRejectDraftToEnded() {
        Campaign campaign = createValidCampaign(LocalDate.now(), LocalDate.now().plusDays(30));
        assertThrows(IllegalStatusTransitionException.class, () ->
                campaign.changeStatus(CampaignStatus.ENDED)
        );
    }

    @Test
    @DisplayName("Transition interdite : DRAFT vers PAUSED lève IllegalStatusTransitionException")
    void shouldRejectDraftToPaused() {
        Campaign campaign = createValidCampaign(LocalDate.now(), LocalDate.now().plusDays(30));
        assertThrows(IllegalStatusTransitionException.class, () ->
                campaign.changeStatus(CampaignStatus.PAUSED)
        );
    }

    @Test
    @DisplayName("Transition interdite : ENDED vers tout autre statut")
    void shouldRejectEndedToAny() {
        Campaign campaign = createValidCampaign(LocalDate.now(), LocalDate.now().plusDays(30));
        campaign.changeStatus(CampaignStatus.ACTIVE);
        campaign.changeStatus(CampaignStatus.ENDED);

        assertThrows(IllegalStatusTransitionException.class, () ->
                campaign.changeStatus(CampaignStatus.ACTIVE)
        );
        assertThrows(IllegalStatusTransitionException.class, () ->
                campaign.changeStatus(CampaignStatus.PAUSED)
        );
    }

    @Test
    @DisplayName("Règle métier : une campagne dont la date de fin est dépassée ne peut pas être activée")
    void shouldRejectActivationOfExpiredCampaign() {
        Campaign campaign = createValidCampaign(LocalDate.now().minusDays(10), LocalDate.now().plusDays(5));
        // On force la date de fin dans le passé pour tester la règle
        campaign.setEndDate(LocalDate.now().minusDays(1));

        assertThrows(BusinessRuleViolationException.class, () ->
                campaign.changeStatus(CampaignStatus.ACTIVE)
        );
    }

    @Test
    @DisplayName("Règle métier : date de fin antérieure ou égale à la date de début rejetée")
    void shouldRejectInvalidDatesOnCreation() {
        Offre offre = new Offre(1L, "Offre", "Desc", "https://url.com", Niche.SPORT);
        assertThrows(BusinessRuleViolationException.class, () ->
                new Campaign(offre, "C1", LocalDate.now(), LocalDate.now().minusDays(1),
                        new BigDecimal("100"), PayoutModel.CPC, new BigDecimal("1.00"))
        );
    }

    @Test
    @DisplayName("Règle métier : budget inférieur ou égal à zéro rejeté")
    void shouldRejectNonPositiveBudget() {
        Offre offre = new Offre(1L, "Offre", "Desc", "https://url.com", Niche.SPORT);
        assertThrows(BusinessRuleViolationException.class, () ->
                new Campaign(offre, "C1", LocalDate.now(), LocalDate.now().plusDays(10),
                        BigDecimal.ZERO, PayoutModel.CPC, new BigDecimal("1.00"))
        );
    }

    @Test
    @DisplayName("Règle métier : pourcentage CPA_PERCENT supérieur à 100 rejeté")
    void shouldRejectInvalidPercentage() {
        Offre offre = new Offre(1L, "Offre", "Desc", "https://url.com", Niche.SPORT);
        assertThrows(BusinessRuleViolationException.class, () ->
                new Campaign(offre, "C1", LocalDate.now(), LocalDate.now().plusDays(10),
                        new BigDecimal("100"), PayoutModel.CPA_PERCENT, new BigDecimal("150"))
        );
    }
}
