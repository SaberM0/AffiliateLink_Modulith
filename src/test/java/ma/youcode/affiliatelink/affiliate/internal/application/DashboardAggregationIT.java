package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import ma.youcode.affiliatelink.affiliate.api.ConversionType;
import ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import ma.youcode.affiliatelink.affiliate.internal.domain.Conversion;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ConversionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest
class DashboardAggregationIT extends PostgresContainerSupport {

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private ClickRepository clickRepository;

    @Autowired
    private ConversionRepository conversionRepository;

    @Autowired
    private CommissionRepository commissionRepository;

    @Autowired
    private CampaignBudgetRepository campaignBudgetRepository;

    @MockitoBean
    private OfferApi offerApi;

    @BeforeEach
    void clean() {
        commissionRepository.deleteAll();
        conversionRepository.deleteAll();
        clickRepository.deleteAll();
        participationRepository.deleteAll();
        campaignBudgetRepository.deleteAll();
    }

    @Test
    @DisplayName("Les agrégats restent exacts par participation et campagne, y compris sans activité")
    void shouldAggregateDashboardMetricsWithoutMultiplyingRowsOrWritingData() {
        Instant now = Instant.now();
        Participation firstParticipation = participationRepository.save(
                new Participation(30L, 1L, "DASHBOARD123456")
        );
        Participation secondParticipation = participationRepository.save(
                new Participation(30L, 2L, "DASHBOARD654321")
        );
        Participation otherPublisherParticipation = participationRepository.save(
                new Participation(31L, 4L, "DASHBOARD456123")
        );

        UUID clickOne = UUID.randomUUID();
        UUID clickTwo = UUID.randomUUID();
        UUID clickThree = UUID.randomUUID();
        UUID clickFour = UUID.randomUUID();
        clickRepository.saveAll(List.of(
                new Click(firstParticipation.getId(), 1L, 10L, "1".repeat(64), clickOne, true, now),
                new Click(firstParticipation.getId(), 1L, 10L, "2".repeat(64), clickTwo, true, now),
                new Click(firstParticipation.getId(), 1L, 10L, "3".repeat(64), clickThree, false, now),
                new Click(secondParticipation.getId(), 2L, 10L, "4".repeat(64), clickFour, true, now),
                new Click(otherPublisherParticipation.getId(), 4L, 20L, "5".repeat(64),
                        UUID.randomUUID(), true, now)
        ));

        Conversion validatedConversion = conversionRepository.save(new Conversion(
                clickOne, firstParticipation.getId(), 1L, 10L, 30L,
                "ORDER-VALIDATED", ConversionType.SALE, new BigDecimal("100.00"), now
        ));
        Conversion rejectedConversion = conversionRepository.save(new Conversion(
                clickTwo, firstParticipation.getId(), 1L, 10L, 30L,
                "ORDER-REJECTED", ConversionType.SALE, new BigDecimal("50.00"), now
        ));

        Commission validated = new Commission(
                1L, firstParticipation.getId(), 10L, 30L, clickOne,
                validatedConversion.getId(), new BigDecimal("50.00"), now
        );
        validated.validate(now);
        Commission rejected = new Commission(
                1L, firstParticipation.getId(), 10L, 30L, clickTwo,
                rejectedConversion.getId(), new BigDecimal("25.00"), now
        );
        rejected.reject("commande annulée", now);
        Commission pending = new Commission(
                2L, secondParticipation.getId(), 10L, 30L, clickFour,
                null, new BigDecimal("10.00"), now
        );
        commissionRepository.saveAll(List.of(validated, rejected, pending));

        CampaignBudget firstBudget = new CampaignBudget(1L, new BigDecimal("1000.00"), now);
        firstBudget.reserve(new BigDecimal("50.00"), now);
        firstBudget.reserve(new BigDecimal("25.00"), now);
        firstBudget.release(new BigDecimal("25.00"), now);
        CampaignBudget secondBudget = new CampaignBudget(2L, new BigDecimal("500.00"), now);
        secondBudget.reserve(new BigDecimal("10.00"), now);
        campaignBudgetRepository.saveAll(List.of(firstBudget, secondBudget));

        PageRequest pageable = PageRequest.of(0, 10, Sort.by("id").ascending());
        List<CampaignDto> campaigns = List.of(
                campaign(1L, 10L, "1000.00"),
                campaign(2L, 10L, "500.00"),
                campaign(3L, 10L, "750.00")
        );
        when(offerApi.getCampaignsByAdvertiserId(10L, pageable))
                .thenReturn(new PageImpl<>(campaigns, pageable, campaigns.size()));

        long clicksBefore = clickRepository.count();
        long conversionsBefore = conversionRepository.count();
        long commissionsBefore = commissionRepository.count();
        BigDecimal remainingBefore = campaignBudgetRepository.findById(1L).orElseThrow().getRemainingBudget();

        Page<DashboardService.PublisherParticipation> publisherPage =
                dashboardService.getPublisherParticipations(30L, pageable);
        Page<DashboardService.AdvertiserCampaign> advertiserPage =
                dashboardService.getAdvertiserCampaigns(10L, pageable);

        assertThat(publisherPage.getTotalElements()).isEqualTo(2);
        DashboardService.PublisherParticipation publisherStats = publisherPage.getContent().stream()
                .filter(row -> row.participationId().equals(firstParticipation.getId()))
                .findFirst()
                .orElseThrow();
        assertThat(publisherStats.billableClicks()).isEqualTo(2);
        assertThat(publisherStats.nonBillableClicks()).isEqualTo(1);
        assertThat(publisherStats.conversions()).isEqualTo(2);
        assertCommissionTotals(publisherStats.commissionsByStatus(), CommissionStatus.VALIDEE, 1, "50.00");
        assertCommissionTotals(publisherStats.commissionsByStatus(), CommissionStatus.EN_ATTENTE, 0, "0.00");
        assertCommissionTotals(publisherStats.commissionsByStatus(), CommissionStatus.REFUSEE, 1, "25.00");
        assertThat(publisherStats.rejectedCommissions())
                .singleElement()
                .satisfies(row -> {
                    assertThat(row.amount()).isEqualByComparingTo("25.00");
                    assertThat(row.reason()).isEqualTo("commande annulée");
                });

        DashboardService.PublisherParticipation pendingStats = publisherPage.getContent().stream()
                .filter(row -> row.participationId().equals(secondParticipation.getId()))
                .findFirst()
                .orElseThrow();
        assertCommissionTotals(pendingStats.commissionsByStatus(), CommissionStatus.EN_ATTENTE, 1, "10.00");

        assertThat(advertiserPage.getTotalElements()).isEqualTo(3);
        DashboardService.AdvertiserCampaign advertiserStats = advertiserPage.getContent().stream()
                .filter(row -> row.campaignId().equals(1L))
                .findFirst()
                .orElseThrow();
        assertThat(advertiserStats.billableClicks()).isEqualTo(2);
        assertThat(advertiserStats.nonBillableClicks()).isEqualTo(1);
        assertThat(advertiserStats.conversions()).isEqualTo(2);
        assertThat(advertiserStats.totalBudget()).isEqualByComparingTo("1000.00");
        assertThat(advertiserStats.committedBudget()).isEqualByComparingTo("50.00");
        assertCommissionTotals(advertiserStats.commissionsByStatus(), CommissionStatus.VALIDEE, 1, "50.00");
        assertCommissionTotals(advertiserStats.commissionsByStatus(), CommissionStatus.REFUSEE, 1, "25.00");
        assertThat(advertiserStats.rejectedCommissions())
                .singleElement()
                .satisfies(row -> assertThat(row.reason()).isEqualTo("commande annulée"));

        DashboardService.AdvertiserCampaign campaignWithoutActivity = advertiserPage.getContent().stream()
                .filter(row -> row.campaignId().equals(3L))
                .findFirst()
                .orElseThrow();
        assertThat(campaignWithoutActivity.billableClicks()).isZero();
        assertThat(campaignWithoutActivity.nonBillableClicks()).isZero();
        assertThat(campaignWithoutActivity.conversions()).isZero();
        assertThat(campaignWithoutActivity.totalBudget()).isEqualByComparingTo("750.00");
        assertThat(campaignWithoutActivity.committedBudget()).isEqualByComparingTo("0.00");

        assertThat(clickRepository.count()).isEqualTo(clicksBefore);
        assertThat(conversionRepository.count()).isEqualTo(conversionsBefore);
        assertThat(commissionRepository.count()).isEqualTo(commissionsBefore);
        assertThat(campaignBudgetRepository.findById(1L).orElseThrow().getRemainingBudget())
                .isEqualByComparingTo(remainingBefore);
    }

    private static CampaignDto campaign(Long id, Long advertiserId, String budget) {
        return new CampaignDto(
                id, id, "Campagne " + id,
                LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal(budget), PayoutModel.CPA_FIXED, new BigDecimal("50.00"),
                CampaignStatus.ACTIVE, advertiserId, "https://brand.ma"
        );
    }

    private static void assertCommissionTotals(List<DashboardService.CommissionStatusTotal> totals,
                                               CommissionStatus status,
                                               long count,
                                               String amount) {
        DashboardService.CommissionStatusTotal total = totals.stream()
                .filter(candidate -> candidate.status() == status)
                .findFirst()
                .orElseThrow();
        assertThat(total.count()).isEqualTo(count);
        assertThat(total.amount()).isEqualByComparingTo(amount);
    }
}
