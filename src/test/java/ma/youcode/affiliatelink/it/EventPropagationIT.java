package ma.youcode.affiliatelink.it;

import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import ma.youcode.affiliatelink.affiliate.internal.application.BudgetExhaustedListener;
import ma.youcode.affiliatelink.affiliate.internal.application.BudgetService;
import ma.youcode.affiliatelink.affiliate.internal.application.CampaignPromotionStoppedListener;
import ma.youcode.affiliatelink.affiliate.internal.application.DashboardService;
import ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.domain.ParticipationStatus;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.event.BudgetExhausted;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.offer.api.CampaignPromotionStopped;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.entity.Campaign;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import ma.youcode.affiliatelink.offer.repository.OffreRepository;
import ma.youcode.affiliatelink.offer.service.CampaignService;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.Advertiser;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.entity.Publisher;
import ma.youcode.affiliatelink.profile.repository.AdvertiserRepository;
import ma.youcode.affiliatelink.profile.repository.PublisherRepository;
import ma.youcode.affiliatelink.profile.service.AdminProfileService;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
@RecordApplicationEvents
class EventPropagationIT extends PostgresContainerSupport {

    @Autowired
    private AdvertiserRepository advertiserRepository;

    @Autowired
    private PublisherRepository publisherRepository;

    @Autowired
    private OffreRepository offreRepository;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private CampaignBudgetRepository campaignBudgetRepository;

    @Autowired
    private ClickRepository clickRepository;

    @Autowired
    private CommissionRepository commissionRepository;

    @Autowired
    private CampaignService campaignService;

    @Autowired
    private AdminProfileService adminProfileService;

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private OfferApi offerApi;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ApplicationEvents applicationEvents;

    @MockitoSpyBean
    private BudgetExhaustedListener budgetExhaustedListener;

    @MockitoSpyBean
    private CampaignPromotionStoppedListener promotionStoppedListener;

    private Advertiser advertiser;
    private Publisher publisher;
    private Offre offre;
    private Campaign campaign;
    private Participation participation;

    @BeforeEach
    void setUpFixture() {
        String suffix = UUID.randomUUID().toString();
        advertiser = new Advertiser(
                suffix + "@events.test", "hash", "Event brand", "Tech", "https://brand.test"
        );
        advertiser.changeStatus(ProfileStatus.ACTIVE);
        advertiser = advertiserRepository.saveAndFlush(advertiser);

        publisher = new Publisher(
                suffix + "-publisher@events.test", "Event", "Publisher", Niche.TECH, "Test", "MA"
        );
        publisher.changeStatus(ProfileStatus.ACTIVE);
        publisher = publisherRepository.saveAndFlush(publisher);

        offre = offreRepository.saveAndFlush(new Offre(
                advertiser.getId(), "Event offer", "Event fixture", "https://brand.test", Niche.TECH
        ));
        campaign = new Campaign(
                offre, "Event campaign", LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("20.00"), PayoutModel.CPC, new BigDecimal("10.00")
        );
        campaign.changeStatus(CampaignStatus.ACTIVE);
        campaign = campaignRepository.saveAndFlush(campaign);
        participation = participationRepository.saveAndFlush(new Participation(
                publisher.getId(), campaign.getId(), UUID.randomUUID().toString().replace("-", "").substring(0, 16)
        ));
    }

    @Test
    @DisplayName("Budget épuisé : pause, désactivation et commissions historiques conservées")
    void exhaustedBudgetPausesCampaignDisablesParticipationAndKeepsCommissionHistory() {
        Commission historicalCommission = saveHistoricalCommission();
        var campaignReference = offerApi.getCampaign(campaign.getId()).orElseThrow();

        assertThat(budgetService.tryReserveForClick(campaignReference, campaign.getPayoutValue())).isTrue();
        assertThat(budgetService.tryReserveForClick(campaignReference, campaign.getPayoutValue())).isTrue();

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(campaignRepository.findById(campaign.getId()).orElseThrow().getStatus())
                    .isEqualTo(CampaignStatus.PAUSED);
            assertThat(participationRepository.findById(participation.getId()).orElseThrow().getStatus())
                    .isEqualTo(ParticipationStatus.DISABLED);
        });

        var publisherDashboard = dashboardService.getPublisherParticipations(
                publisher.getId(), PageRequest.of(0, 20)
        );
        var historical = publisherDashboard.getContent().stream()
                .filter(row -> row.participationId().equals(participation.getId()))
                .findFirst()
                .orElseThrow();
        assertThat(historical.commissionsByStatus())
                .filteredOn(total -> total.status() == CommissionStatus.EN_ATTENTE)
                .singleElement()
                .satisfies(total -> {
                    assertThat(total.count()).isEqualTo(1);
                    assertThat(total.amount()).isEqualByComparingTo("5.00");
                });
        assertThat(commissionRepository.findById(historicalCommission.getId())).isPresent();
    }

    @Test
    @DisplayName("Un ancien événement est ignoré lorsque le budget a été reconstitué")
    void staleBudgetEventDoesNotPauseCampaignAfterBudgetRestoration() {
        CampaignBudget budget = new CampaignBudget(campaign.getId(), campaign.getBudget(), Instant.now());
        budget.reserve(campaign.getBudget(), Instant.now());
        budget.markExhausted(Instant.now());
        campaignBudgetRepository.saveAndFlush(budget);
        budgetService.release(campaign.getId(), campaign.getBudget());

        BudgetExhausted staleEvent = new BudgetExhausted(campaign.getId());
        new TransactionTemplate(transactionManager).executeWithoutResult(
                status -> eventPublisher.publishEvent(staleEvent)
        );

        verify(budgetExhaustedListener, timeout(5000)).onBudgetExhausted(staleEvent);
        assertThat(campaignRepository.findById(campaign.getId()).orElseThrow().getStatus())
                .isEqualTo(CampaignStatus.ACTIVE);
        assertThat(participationRepository.findById(participation.getId()).orElseThrow().getStatus())
                .isEqualTo(ParticipationStatus.ACTIVE);
    }

    @Test
    @DisplayName("Les événements d'arrêt répétés désactivent la participation de façon idempotente")
    void duplicateCampaignStoppedEventsHaveNoAdditionalEffect() {
        CampaignPromotionStopped event = new CampaignPromotionStopped(campaign.getId());
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            eventPublisher.publishEvent(event);
            eventPublisher.publishEvent(event);
        });

        verify(promotionStoppedListener, timeout(5000).times(2)).onCampaignPromotionStopped(event);
        assertThat(participationRepository.findById(participation.getId()).orElseThrow().getStatus())
                .isEqualTo(ParticipationStatus.DISABLED);
        var disabledParticipations = participationRepository.findByCampaignIdAndStatus(
                campaign.getId(), ParticipationStatus.DISABLED
        );
        assertThat(disabledParticipations).hasSize(1);
        assertThat(disabledParticipations.get(0).getId()).isEqualTo(participation.getId());
        assertThat(participationRepository.findByCampaignIdAndStatus(
                campaign.getId(), ParticipationStatus.ACTIVE
        )).isEmpty();
    }

    @Test
    @DisplayName("La suspension entraîne la pause puis la désactivation de participation")
    void advertiserSuspensionPausesCampaignAndDisablesParticipation() {
        adminProfileService.updateProfileStatus(
                advertiser.getId(), new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED)
        );

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(campaignRepository.findById(campaign.getId()).orElseThrow().getStatus())
                    .isEqualTo(CampaignStatus.PAUSED);
            assertThat(participationRepository.findById(participation.getId()).orElseThrow().getStatus())
                    .isEqualTo(ParticipationStatus.DISABLED);
        });
    }

    @Test
    @DisplayName("Une pause manuelle désactive les participations et une réactivation ne les réactive pas")
    void manualPauseDisablesParticipationAndReactivationKeepsItDisabled() {
        campaignService.updateCampaignStatus(
                campaign.getId(), new UpdateCampaignStatusRequest(CampaignStatus.PAUSED), advertiser.getId()
        );

        awaitParticipationDisabled();
        campaignService.updateCampaignStatus(
                campaign.getId(), new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE), advertiser.getId()
        );

        assertThat(campaignRepository.findById(campaign.getId()).orElseThrow().getStatus())
                .isEqualTo(CampaignStatus.ACTIVE);
        assertThat(participationRepository.findById(participation.getId()).orElseThrow().getStatus())
                .isEqualTo(ParticipationStatus.DISABLED);
    }

    @Test
    @DisplayName("L'archivage désactive les participations")
    void archiveDisablesParticipation() {
        campaignService.updateCampaignStatus(
                campaign.getId(), new UpdateCampaignStatusRequest(CampaignStatus.ARCHIVED), advertiser.getId()
        );

        awaitParticipationDisabled();
    }

    @Test
    @DisplayName("ENDED conserve les participations actives et ne publie pas d'arrêt de promotion")
    void endedCampaignDoesNotDisableParticipation() {
        campaignService.updateCampaignStatus(
                campaign.getId(), new UpdateCampaignStatusRequest(CampaignStatus.ENDED), advertiser.getId()
        );

        assertThat(applicationEvents.stream(CampaignPromotionStopped.class))
                .noneMatch(event -> event.campaignId().equals(campaign.getId()));
        assertThat(participationRepository.findById(participation.getId()).orElseThrow().getStatus())
                .isEqualTo(ParticipationStatus.ACTIVE);
    }

    private Commission saveHistoricalCommission() {
        UUID clickId = UUID.randomUUID();
        clickRepository.saveAndFlush(new Click(
                participation.getId(),
                campaign.getId(),
                advertiser.getId(),
                "0".repeat(64),
                clickId,
                true,
                Instant.now()
        ));
        return commissionRepository.saveAndFlush(new Commission(
                campaign.getId(),
                participation.getId(),
                advertiser.getId(),
                publisher.getId(),
                clickId,
                null,
                new BigDecimal("5.00"),
                Instant.now()
        ));
    }

    private void awaitParticipationDisabled() {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(participationRepository.findById(participation.getId()).orElseThrow().getStatus())
                        .isEqualTo(ParticipationStatus.DISABLED)
        );
    }
}
