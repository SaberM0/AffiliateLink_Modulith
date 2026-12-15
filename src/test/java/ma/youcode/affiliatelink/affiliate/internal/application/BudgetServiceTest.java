package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.common.event.BudgetExhausted;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BudgetServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-15T09:00:00Z");

    @Mock
    private CampaignBudgetRepository campaignBudgetRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private BudgetService budgetService;

    @BeforeEach
    void setUp() {
        budgetService = new BudgetService(
                campaignBudgetRepository,
                eventPublisher,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    @DisplayName("Scénario 4.1 : réserve 50 MAD sur 1000 MAD sans épuiser le budget")
    void shouldReservePostbackBudgetWithoutExhausting() {
        CampaignDto campaign = campaign(1L, "1000.00", PayoutModel.CPA_FIXED, "50.00");
        CampaignBudget budget = new CampaignBudget(1L, new BigDecimal("1000.00"), FIXED_NOW);
        when(campaignBudgetRepository.findByCampaignIdForUpdate(1L)).thenReturn(Optional.of(budget));

        budgetService.reserveForPostback(campaign, new BigDecimal("50.00"));

        assertThat(budget.getRemainingBudget()).isEqualByComparingTo("950.00");
        assertThat(budget.isExhausted()).isFalse();
        verify(eventPublisher, never()).publishEvent(any());
        verify(campaignBudgetRepository).save(budget);
    }

    @Test
    @DisplayName("Scénario 4.2 : CPC à 400 MAD sur 1000 MAD -> le 2e clic laisse 200 MAD (< 400) et publie BudgetExhausted")
    void shouldPublishBudgetExhaustedWhenRemainingBecomesInsufficientForNextCpcClick() {
        CampaignDto cpcCampaign = campaign(2L, "1000.00", PayoutModel.CPC, "400.00");
        CampaignBudget budget = new CampaignBudget(2L, new BigDecimal("1000.00"), FIXED_NOW);
        when(campaignBudgetRepository.findByCampaignIdForUpdate(2L)).thenReturn(Optional.of(budget));

        boolean first = budgetService.tryReserveForClick(cpcCampaign, new BigDecimal("400.00"));
        assertThat(first).isTrue();
        assertThat(budget.getRemainingBudget()).isEqualByComparingTo("600.00");
        assertThat(budget.isExhausted()).isFalse();
        verify(eventPublisher, never()).publishEvent(any());

        boolean second = budgetService.tryReserveForClick(cpcCampaign, new BigDecimal("400.00"));
        assertThat(second).isTrue();
        assertThat(budget.getRemainingBudget()).isEqualByComparingTo("200.00");
        assertThat(budget.isExhausted()).isTrue();

        ArgumentCaptor<BudgetExhausted> eventCaptor = ArgumentCaptor.forClass(BudgetExhausted.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().campaignId()).isEqualTo(2L);

        boolean third = budgetService.tryReserveForClick(cpcCampaign, new BigDecimal("400.00"));
        assertThat(third).isFalse();
        assertThat(budget.getRemainingBudget()).isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName("Scénario 4.3 : postback refusé en 409 quand le budget restant est insuffisant")
    void shouldThrow409WhenBudgetInsufficientForPostback() {
        CampaignDto campaign = campaign(1L, "1000.00", PayoutModel.CPA_FIXED, "50.00");
        CampaignBudget budget = new CampaignBudget(1L, new BigDecimal("1000.00"), FIXED_NOW);
        budget.reserve(new BigDecimal("1000.00"), FIXED_NOW);
        when(campaignBudgetRepository.findByCampaignIdForUpdate(1L)).thenReturn(Optional.of(budget));

        assertThatThrownBy(() -> budgetService.reserveForPostback(campaign, new BigDecimal("50.00")))
                .isInstanceOf(ParticipationException.class)
                .satisfies(ex -> {
                    ParticipationException pe = (ParticipationException) ex;
                    assertThat(pe.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(pe.getCode()).isEqualTo("BUDGET_INSUFFICIENT");
                });

        verify(campaignBudgetRepository, never()).save(any());
    }

    @Test
    @DisplayName("Scénario 5.2 : rend au budget le montant d'une commission refusée")
    void shouldReleaseCommissionAmountAfterRejection() {
        CampaignBudget budget = new CampaignBudget(1L, new BigDecimal("1000.00"), FIXED_NOW);
        budget.reserve(new BigDecimal("100.00"), FIXED_NOW);
        when(campaignBudgetRepository.findByCampaignIdForUpdate(1L)).thenReturn(Optional.of(budget));

        budgetService.release(1L, new BigDecimal("50.00"));

        assertThat(budget.getRemainingBudget()).isEqualByComparingTo("950.00");
        assertThat(budget.isExhausted()).isFalse();
        verify(campaignBudgetRepository).save(budget);
    }

    private static CampaignDto campaign(Long id, String budget, PayoutModel model, String payoutValue) {
        return new CampaignDto(
                id, 1L, "Campagne", null, null,
                new BigDecimal(budget), model, new BigDecimal(payoutValue),
                CampaignStatus.ACTIVE, 10L, "https://brand.ma"
        );
    }
}
