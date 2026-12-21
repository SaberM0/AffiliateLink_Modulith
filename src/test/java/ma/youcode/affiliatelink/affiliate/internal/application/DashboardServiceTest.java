package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private ClickRepository clickRepository;

    @Mock
    private ConversionRepository conversionRepository;

    @Mock
    private CommissionRepository commissionRepository;

    @Mock
    private CampaignBudgetRepository campaignBudgetRepository;

    @Mock
    private OfferApi offerApi;

    private DashboardService dashboardService;

    @BeforeEach
    void setUp() {
        dashboardService = new DashboardService(
                participationRepository,
                clickRepository,
                conversionRepository,
                commissionRepository,
                campaignBudgetRepository,
                offerApi
        );
    }

    @Test
    void shouldReturnZeroCountsAndEachCommissionStatusForParticipationWithoutActivity() {
        UUID participationId = UUID.randomUUID();
        Participation participation = new Participation(30L, 10L, "DASHBOARD123456");
        participation.setId(participationId);
        PageRequest pageable = PageRequest.of(0, 10);
        when(participationRepository.findByPublisherId(30L, pageable))
                .thenReturn(new PageImpl<>(List.of(participation), pageable, 1));
        when(clickRepository.aggregateByParticipationIds(List.of(participationId))).thenReturn(List.of());
        when(conversionRepository.aggregateByParticipationIds(List.of(participationId))).thenReturn(List.of());
        when(commissionRepository.aggregateByParticipationIds(List.of(participationId))).thenReturn(List.of());
        when(commissionRepository.findByParticipationIdInAndStatusOrderByCreatedAtAscIdAsc(
                List.of(participationId), CommissionStatus.REFUSEE
        )).thenReturn(List.of());

        Page<DashboardService.PublisherParticipation> result =
                dashboardService.getPublisherParticipations(30L, pageable);

        DashboardService.PublisherParticipation row = result.getContent().get(0);
        assertThat(row.billableClicks()).isZero();
        assertThat(row.nonBillableClicks()).isZero();
        assertThat(row.conversions()).isZero();
        assertThat(row.commissionsByStatus())
                .extracting(DashboardService.CommissionStatusTotal::status)
                .containsExactly(CommissionStatus.EN_ATTENTE, CommissionStatus.VALIDEE, CommissionStatus.REFUSEE);
        assertThat(row.commissionsByStatus())
                .allSatisfy(status -> {
                    assertThat(status.count()).isZero();
                    assertThat(status.amount()).isEqualByComparingTo(BigDecimal.ZERO);
                });
        assertThat(row.rejectedCommissions()).isEmpty();
    }

    @Test
    void shouldCalculateCommittedBudgetFromPersistedTotalAndRemainingBudget() {
        Long campaignId = 20L;
        PageRequest pageable = PageRequest.of(0, 10);
        CampaignDto campaign = new CampaignDto(
                campaignId, 5L, "Campagne", null, null,
                new BigDecimal("1000.00"), PayoutModel.CPA_FIXED, new BigDecimal("50.00"),
                CampaignStatus.ACTIVE, 10L, "https://brand.ma"
        );
        when(offerApi.getCampaignsByAdvertiserId(10L, pageable))
                .thenReturn(new PageImpl<>(List.of(campaign), pageable, 1));
        when(clickRepository.aggregateByCampaignIds(List.of(campaignId))).thenReturn(List.of());
        when(conversionRepository.aggregateByCampaignIds(List.of(campaignId))).thenReturn(List.of());
        when(commissionRepository.aggregateByCampaignIds(List.of(campaignId))).thenReturn(List.of());
        when(commissionRepository.findByCampaignIdInAndStatusOrderByCreatedAtAscIdAsc(
                List.of(campaignId), CommissionStatus.REFUSEE
        )).thenReturn(List.of());
        CampaignBudget budget = new CampaignBudget(campaignId, new BigDecimal("1000.00"), Instant.now());
        budget.reserve(new BigDecimal("50.00"), Instant.now());
        when(campaignBudgetRepository.findAllById(List.of(campaignId))).thenReturn(List.of(budget));

        Page<DashboardService.AdvertiserCampaign> result =
                dashboardService.getAdvertiserCampaigns(10L, pageable);

        assertThat(result.getContent().get(0).totalBudget()).isEqualByComparingTo("1000.00");
        assertThat(result.getContent().get(0).committedBudget()).isEqualByComparingTo("50.00");
    }

    @Test
    void shouldRejectAdvertiserRequestForCampaignOwnedBySomeoneElse() {
        CampaignDto foreignCampaign = new CampaignDto(
                42L, 5L, "Campagne étrangère", null, null,
                new BigDecimal("1000.00"), PayoutModel.CPA_FIXED, new BigDecimal("50.00"),
                CampaignStatus.ACTIVE, 99L, "https://brand.ma"
        );
        when(offerApi.getCampaign(42L)).thenReturn(Optional.of(foreignCampaign));

        assertThatThrownBy(() -> dashboardService.getAdvertiserCampaign(10L, 42L))
                .isInstanceOf(AccessDeniedException.class);
    }
}
