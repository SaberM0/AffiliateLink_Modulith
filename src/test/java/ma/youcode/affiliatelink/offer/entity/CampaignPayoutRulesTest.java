package ma.youcode.affiliatelink.offer.entity;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CampaignPayoutRulesTest {

    @ParameterizedTest(name = "montant strictement positif accepté pour {0}")
    @EnumSource(value = PayoutModel.class, names = {"CPC", "CPL", "CPA_FIXED"})
    void shouldAcceptPositiveAmountForFixedPayoutModels(PayoutModel model) {
        assertThatCode(() -> createCampaign(model, new BigDecimal("1.50")))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "montant <= 0 rejeté pour {0}")
    @EnumSource(value = PayoutModel.class, names = {"CPC", "CPL", "CPA_FIXED"})
    void shouldRejectNonPositiveAmountForFixedPayoutModels(PayoutModel model) {
        Offre offre = offre();

        assertThatThrownBy(() -> new Campaign(
                offre, "C1", LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("100"), model, BigDecimal.ZERO
        )).isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("strictement positif");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "50", "100"})
    void shouldAcceptPercentageBetweenZeroAndOneHundred(String percent) {
        assertThatCode(() -> createCampaign(PayoutModel.CPA_PERCENT, new BigDecimal(percent)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Un pourcentage CPA_PERCENT supérieur à 100 est rejeté")
    void shouldRejectPercentageAboveOneHundred() {
        Offre offre = offre();

        assertThatThrownBy(() -> new Campaign(
                offre, "C1", LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("100"), PayoutModel.CPA_PERCENT, new BigDecimal("100.01")
        )).isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("entre 0 et 100");
    }

    @Test
    @DisplayName("Un pourcentage CPA_PERCENT négatif est rejeté")
    void shouldRejectNegativePercentage() {
        Offre offre = offre();

        assertThatThrownBy(() -> new Campaign(
                offre, "C1", LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("100"), PayoutModel.CPA_PERCENT, new BigDecimal("-1")
        )).isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    @DisplayName("La date de fin doit être postérieure à la date de début")
    void shouldRejectEndDateNotAfterStartDate() {
        Offre offre = offre();
        LocalDate today = LocalDate.now();

        assertThatThrownBy(() -> new Campaign(
                offre, "C1", today, today,
                new BigDecimal("100"), PayoutModel.CPC, new BigDecimal("1.00")
        )).isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("postérieure");
    }

    @Test
    @DisplayName("Le budget doit être strictement positif")
    void shouldRejectNonPositiveBudget() {
        Offre offre = offre();

        assertThatThrownBy(() -> new Campaign(
                offre, "C1", LocalDate.now(), LocalDate.now().plusDays(5),
                BigDecimal.ZERO, PayoutModel.CPC, new BigDecimal("1.00")
        )).isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("budget");
    }

    @Test
    void shouldKeepValidCampaignFieldsAfterConstruction() {
        Campaign campaign = createCampaign(PayoutModel.CPL, new BigDecimal("12.00"));

        assertThat(campaign.getPayoutModel()).isEqualTo(PayoutModel.CPL);
        assertThat(campaign.getPayoutValue()).isEqualByComparingTo("12.00");
        assertThat(campaign.getEndDate()).isAfter(campaign.getStartDate());
    }

    private static Campaign createCampaign(PayoutModel model, BigDecimal payoutValue) {
        return new Campaign(
                offre(), "C1", LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("100"), model, payoutValue
        );
    }

    private static Offre offre() {
        return new Offre(1L, "Offre", "Desc", "https://url.com", Niche.SPORT);
    }
}
