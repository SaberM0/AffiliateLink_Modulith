package ma.youcode.affiliatelink.offer.entity;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.stream.Stream;

import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CampaignStatusTransitionTest {

    @Test
    @DisplayName("Une campagne est créée au statut DRAFT")
    void shouldInitializeCampaignAsDraft() {
        Campaign campaign = validCampaign();

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.DRAFT);
    }

    @ParameterizedTest(name = "transition autorisée {0} -> {1}")
    @MethodSource("allowedTransitions")
    void shouldAllowLegalCampaignStatusTransitions(CampaignStatus from, CampaignStatus to) {
        Campaign campaign = campaignInStatus(from);

        campaign.changeStatus(to);

        assertThat(campaign.getStatus()).isEqualTo(to);
    }

    @ParameterizedTest(name = "transition interdite {0} -> {1}")
    @MethodSource("forbiddenTransitions")
    void shouldRejectIllegalCampaignStatusTransitions(CampaignStatus from, CampaignStatus to) {
        Campaign campaign = campaignInStatus(from);

        assertThatThrownBy(() -> campaign.changeStatus(to))
                .isInstanceOf(IllegalStatusTransitionException.class);
        assertThat(campaign.getStatus()).isEqualTo(from);
    }

    static Stream<Arguments> allowedTransitions() {
        return Stream.of(
                Arguments.of(CampaignStatus.DRAFT, CampaignStatus.ACTIVE),
                Arguments.of(CampaignStatus.DRAFT, CampaignStatus.ARCHIVED),
                Arguments.of(CampaignStatus.ACTIVE, CampaignStatus.PAUSED),
                Arguments.of(CampaignStatus.ACTIVE, CampaignStatus.ENDED),
                Arguments.of(CampaignStatus.ACTIVE, CampaignStatus.ARCHIVED),
                Arguments.of(CampaignStatus.PAUSED, CampaignStatus.ACTIVE),
                Arguments.of(CampaignStatus.PAUSED, CampaignStatus.ENDED),
                Arguments.of(CampaignStatus.PAUSED, CampaignStatus.ARCHIVED),
                Arguments.of(CampaignStatus.ENDED, CampaignStatus.ARCHIVED)
        );
    }

    static Stream<Arguments> forbiddenTransitions() {
        return Stream.of(
                Arguments.of(CampaignStatus.DRAFT, CampaignStatus.DRAFT),
                Arguments.of(CampaignStatus.DRAFT, CampaignStatus.PAUSED),
                Arguments.of(CampaignStatus.DRAFT, CampaignStatus.ENDED),
                Arguments.of(CampaignStatus.ACTIVE, CampaignStatus.ACTIVE),
                Arguments.of(CampaignStatus.ACTIVE, CampaignStatus.DRAFT),
                Arguments.of(CampaignStatus.PAUSED, CampaignStatus.PAUSED),
                Arguments.of(CampaignStatus.PAUSED, CampaignStatus.DRAFT),
                Arguments.of(CampaignStatus.ENDED, CampaignStatus.DRAFT),
                Arguments.of(CampaignStatus.ENDED, CampaignStatus.ACTIVE),
                Arguments.of(CampaignStatus.ENDED, CampaignStatus.PAUSED),
                Arguments.of(CampaignStatus.ENDED, CampaignStatus.ENDED),
                Arguments.of(CampaignStatus.ARCHIVED, CampaignStatus.DRAFT),
                Arguments.of(CampaignStatus.ARCHIVED, CampaignStatus.ACTIVE),
                Arguments.of(CampaignStatus.ARCHIVED, CampaignStatus.PAUSED),
                Arguments.of(CampaignStatus.ARCHIVED, CampaignStatus.ENDED),
                Arguments.of(CampaignStatus.ARCHIVED, CampaignStatus.ARCHIVED)
        );
    }

    @Test
    @DisplayName("Une campagne dont la date de fin est dépassée ne peut pas être activée")
    void shouldRejectActivationWhenEndDateIsPast() {
        Campaign campaign = validCampaign();
        campaign.setEndDate(LocalDate.now().minusDays(1));

        assertThatThrownBy(() -> campaign.changeStatus(CampaignStatus.ACTIVE))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("date de fin est dépassée");
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.DRAFT);
    }

    @Test
    @DisplayName("Une transition vers un statut null est interdite")
    void shouldRejectNullTargetStatus() {
        Campaign campaign = validCampaign();

        assertThatThrownBy(() -> campaign.changeStatus(null))
                .isInstanceOf(IllegalStatusTransitionException.class);
    }

    private static Campaign validCampaign() {
        Offre offre = new Offre(1L, "Offre Test", "Desc", "https://landing.com", Niche.TECH);
        return new Campaign(
                offre,
                "Campagne Black Friday",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                new BigDecimal("1000.00"),
                PayoutModel.CPC,
                new BigDecimal("0.50")
        );
    }

    private static Campaign campaignInStatus(CampaignStatus status) {
        Campaign campaign = validCampaign();
        switch (status) {
            case DRAFT -> {
            }
            case ACTIVE -> campaign.changeStatus(CampaignStatus.ACTIVE);
            case PAUSED -> {
                campaign.changeStatus(CampaignStatus.ACTIVE);
                campaign.changeStatus(CampaignStatus.PAUSED);
            }
            case ENDED -> {
                campaign.changeStatus(CampaignStatus.ACTIVE);
                campaign.changeStatus(CampaignStatus.ENDED);
            }
            case ARCHIVED -> campaign.changeStatus(CampaignStatus.ARCHIVED);
        }
        return campaign;
    }
}
