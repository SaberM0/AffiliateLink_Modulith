package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.api.ConversionType;
import ma.youcode.affiliatelink.affiliate.internal.application.ConversionService;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget;
import ma.youcode.affiliatelink.affiliate.internal.application.TrackingService;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ConversionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.web.PostbackRequest;
import ma.youcode.affiliatelink.common.event.BudgetExhausted;
import ma.youcode.affiliatelink.affiliate.internal.application.ParticipationException;
import ma.youcode.affiliatelink.affiliate.internal.application.ParticipationService;
import ma.youcode.affiliatelink.affiliate.internal.domain.Conversion;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.entity.Campaign;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import ma.youcode.affiliatelink.offer.repository.OffreRepository;
import ma.youcode.affiliatelink.offer.service.CampaignService;
import ma.youcode.affiliatelink.profile.ProfileApi;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(SpendStatusLockingIT.BudgetEventTestConfiguration.class)
@RecordApplicationEvents
class SpendStatusLockingIT extends PostgresContainerSupport {

    @Autowired
    private ProfileApi profileApi;

    @Autowired
    private OfferApi offerApi;

    @Autowired
    private AdminProfileService adminProfileService;

    @Autowired
    private CampaignService campaignService;

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private TrackingService trackingService;

    @Autowired
    private ConversionService conversionService;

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
    private ClickRepository clickRepository;

    @Autowired
    private ConversionRepository conversionRepository;

    @MockitoSpyBean
    private CommissionRepository commissionRepository;

    @Autowired
    private CampaignBudgetRepository campaignBudgetRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private BudgetEventProbe budgetEventProbe;

    private TransactionTemplate transactionTemplate;
    private Advertiser advertiser;
    private Offre offre;
    private Campaign campaign;
    private Publisher publisher;

    @BeforeEach
    void setUpFixture() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        budgetEventProbe.clear();

        String suffix = UUID.randomUUID().toString();
        advertiser = new Advertiser(
                suffix + "@locking.test", "hash", "Locking brand", "Tech", "https://brand.test"
        );
        advertiser.changeStatus(ProfileStatus.ACTIVE);
        advertiser = advertiserRepository.saveAndFlush(advertiser);

        offre = new Offre(
                advertiser.getId(), "Locking offer", "Concurrency fixture", "https://brand.test", Niche.TECH
        );
        offre = offreRepository.saveAndFlush(offre);

        campaign = new Campaign(
                offre, "Locking campaign",
                LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("1000.00"), PayoutModel.CPA_FIXED, new BigDecimal("50.00")
        );
        campaign.changeStatus(CampaignStatus.ACTIVE);
        campaign = campaignRepository.saveAndFlush(campaign);

        publisher = new Publisher(
                suffix + "-publisher@locking.test", "Publisher", "Fixture", Niche.TECH, "Test", "MA"
        );
        publisher.changeStatus(ProfileStatus.ACTIVE);
        publisher = publisherRepository.saveAndFlush(publisher);
    }

    @Test
    @DisplayName("Les API de verrouillage MANDATORY refusent un appel sans transaction")
    void lockApisRequireAnExistingTransaction() {
        assertThatThrownBy(() -> profileApi.lockAdvertiserAndIsActive(advertiser.getId()))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
        assertThatThrownBy(() -> offerApi.lockCampaignForUpdate(campaign.getId()))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
    }

    @Test
    @DisplayName("Une suspension attend un vrai clic CPC et interdit les clics suivants")
    void suspensionWaitsForRealCpcClickAndRejectsSubsequentClick() throws Exception {
        Campaign cpcCampaign = createCpcCampaign(new BigDecimal("1000.00"), new BigDecimal("50.00"));
        Participation participation = createParticipation(cpcCampaign);
        CountDownLatch clickPersisted = new CountDownLatch(1);
        CountDownLatch releaseClick = new CountDownLatch(1);
        CountDownLatch suspensionAttempting = new CountDownLatch(1);
        AtomicInteger waitingBackendPid = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<TrackingService.RedirectInfo> click = startSpendingTransactionAndHold(
                    executor,
                    () -> trackingService.registerClick(participation.getAffiliateCode(), "203.0.113.10"),
                    clickPersisted,
                    releaseClick
            );
            assertThat(clickPersisted.await(5, TimeUnit.SECONDS)).isTrue();

            Future<?> suspension = startStatusChange(
                    executor,
                    waitingBackendPid,
                    suspensionAttempting,
                    () -> adminProfileService.updateProfileStatus(
                            advertiser.getId(), new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED)
                    )
            );
            assertThat(suspensionAttempting.await(5, TimeUnit.SECONDS)).isTrue();
            awaitDatabaseBlock(waitingBackendPid.get());
            releaseClick.countDown();

            assertThat(click.get(10, TimeUnit.SECONDS).destinationUrl()).isEqualTo(offre.getLandingUrl());
            suspension.get(10, TimeUnit.SECONDS);
        } finally {
            releaseClick.countDown();
            executor.shutdownNow();
        }

        assertThat(profileApi.isActive(advertiser.getId())).isFalse();
        assertSingleCpcSpend(cpcCampaign, participation, "950.00");
        assertThatThrownBy(() -> trackingService.registerClick(
                participation.getAffiliateCode(), "203.0.113.11"
        )).isInstanceOf(ParticipationException.class)
                .satisfies(exception -> {
                    ParticipationException failure = (ParticipationException) exception;
                    assertThat(failure.getStatus()).isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
                    assertThat(failure.getCode()).isEqualTo("ADVERTISER_NOT_ACTIVE");
                });
        assertSingleCpcSpend(cpcCampaign, participation, "950.00");
    }

    @Test
    @DisplayName("Une suspension attend un vrai postback et interdit les postbacks suivants")
    void suspensionWaitsForRealPostbackAndRejectsSubsequentPostback() throws Exception {
        Participation participation = createParticipation(campaign);
        UUID clickId = createBillableClick(participation, campaign);
        String firstOrderId = "SUSPENSION-" + UUID.randomUUID();
        CountDownLatch postbackPersisted = new CountDownLatch(1);
        CountDownLatch releasePostback = new CountDownLatch(1);
        CountDownLatch suspensionAttempting = new CountDownLatch(1);
        AtomicInteger waitingBackendPid = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<ConversionService.PostbackResult> postback = startSpendingTransactionAndHold(
                    executor,
                    () -> conversionService.register(advertiser.getId(), postback(clickId, firstOrderId)),
                    postbackPersisted,
                    releasePostback
            );
            assertThat(postbackPersisted.await(5, TimeUnit.SECONDS)).isTrue();

            Future<?> suspension = startStatusChange(
                    executor,
                    waitingBackendPid,
                    suspensionAttempting,
                    () -> adminProfileService.updateProfileStatus(
                            advertiser.getId(), new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED)
                    )
            );
            assertThat(suspensionAttempting.await(5, TimeUnit.SECONDS)).isTrue();
            awaitDatabaseBlock(waitingBackendPid.get());
            releasePostback.countDown();

            assertThat(postback.get(10, TimeUnit.SECONDS).created()).isTrue();
            suspension.get(10, TimeUnit.SECONDS);
        } finally {
            releasePostback.countDown();
            executor.shutdownNow();
        }

        assertSinglePostbackSpend(campaign, "950.00");
        assertThatThrownBy(() -> conversionService.register(
                advertiser.getId(), postback(clickId, "SUSPENDED-" + UUID.randomUUID())
        )).isInstanceOf(ParticipationException.class)
                .satisfies(exception -> {
                    ParticipationException failure = (ParticipationException) exception;
                    assertThat(failure.getStatus()).isEqualTo(org.springframework.http.HttpStatus.CONFLICT);
                    assertThat(failure.getCode()).isEqualTo("ADVERTISER_NOT_ACTIVE");
                });
        assertSinglePostbackSpend(campaign, "950.00");
    }

    @Test
    @DisplayName("Une pause attend un vrai clic CPC et interdit les clics suivants")
    void pauseWaitsForRealCpcClickAndRejectsSubsequentClick() throws Exception {
        Campaign cpcCampaign = createCpcCampaign(new BigDecimal("1000.00"), new BigDecimal("50.00"));
        Participation participation = createParticipation(cpcCampaign);
        CountDownLatch clickPersisted = new CountDownLatch(1);
        CountDownLatch releaseClick = new CountDownLatch(1);
        CountDownLatch pauseAttempting = new CountDownLatch(1);
        AtomicInteger waitingBackendPid = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<TrackingService.RedirectInfo> click = startSpendingTransactionAndHold(
                    executor,
                    () -> trackingService.registerClick(participation.getAffiliateCode(), "203.0.113.20"),
                    clickPersisted,
                    releaseClick
            );
            assertThat(clickPersisted.await(5, TimeUnit.SECONDS)).isTrue();

            Future<?> pause = startStatusChange(
                    executor,
                    waitingBackendPid,
                    pauseAttempting,
                    () -> campaignService.updateCampaignStatus(
                            cpcCampaign.getId(),
                            new UpdateCampaignStatusRequest(CampaignStatus.PAUSED),
                            advertiser.getId()
                    )
            );
            assertThat(pauseAttempting.await(5, TimeUnit.SECONDS)).isTrue();
            awaitDatabaseBlock(waitingBackendPid.get());
            releaseClick.countDown();

            assertThat(click.get(10, TimeUnit.SECONDS).destinationUrl()).isEqualTo(offre.getLandingUrl());
            pause.get(10, TimeUnit.SECONDS);
        } finally {
            releaseClick.countDown();
            executor.shutdownNow();
        }

        assertThat(campaignRepository.findById(cpcCampaign.getId()).orElseThrow().getStatus())
                .isEqualTo(CampaignStatus.PAUSED);
        assertSingleCpcSpend(cpcCampaign, participation, "950.00");
        assertThatThrownBy(() -> trackingService.registerClick(
                participation.getAffiliateCode(), "203.0.113.21"
        )).isInstanceOf(ParticipationException.class)
                .satisfies(exception -> {
                    ParticipationException failure = (ParticipationException) exception;
                    assertThat(failure.getStatus()).isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
                    assertThat(failure.getCode()).isIn("CAMPAIGN_NOT_ACTIVE", "PARTICIPATION_DISABLED");
                });
        assertSingleCpcSpend(cpcCampaign, participation, "950.00");
    }

    @Test
    @DisplayName("Une pause attend un vrai postback et interdit les postbacks suivants")
    void pauseWaitsForRealPostbackAndRejectsSubsequentPostback() throws Exception {
        Participation participation = createParticipation(campaign);
        UUID clickId = createBillableClick(participation, campaign);
        String firstOrderId = "PAUSE-" + UUID.randomUUID();
        CountDownLatch postbackPersisted = new CountDownLatch(1);
        CountDownLatch releasePostback = new CountDownLatch(1);
        CountDownLatch pauseAttempting = new CountDownLatch(1);
        AtomicInteger waitingBackendPid = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<ConversionService.PostbackResult> postback = startSpendingTransactionAndHold(
                    executor,
                    () -> conversionService.register(advertiser.getId(), postback(clickId, firstOrderId)),
                    postbackPersisted,
                    releasePostback
            );
            assertThat(postbackPersisted.await(5, TimeUnit.SECONDS)).isTrue();

            Future<?> pause = startStatusChange(
                    executor,
                    waitingBackendPid,
                    pauseAttempting,
                    () -> campaignService.updateCampaignStatus(
                            campaign.getId(),
                            new UpdateCampaignStatusRequest(CampaignStatus.PAUSED),
                            advertiser.getId()
                    )
            );
            assertThat(pauseAttempting.await(5, TimeUnit.SECONDS)).isTrue();
            awaitDatabaseBlock(waitingBackendPid.get());
            releasePostback.countDown();

            assertThat(postback.get(10, TimeUnit.SECONDS).created()).isTrue();
            pause.get(10, TimeUnit.SECONDS);
        } finally {
            releasePostback.countDown();
            executor.shutdownNow();
        }

        assertThat(campaignRepository.findById(campaign.getId()).orElseThrow().getStatus())
                .isEqualTo(CampaignStatus.PAUSED);
        assertSinglePostbackSpend(campaign, "950.00");
        assertThatThrownBy(() -> conversionService.register(
                advertiser.getId(), postback(clickId, "PAUSED-" + UUID.randomUUID())
        )).isInstanceOf(ParticipationException.class)
                .satisfies(exception -> {
                    ParticipationException failure = (ParticipationException) exception;
                    assertThat(failure.getStatus()).isEqualTo(org.springframework.http.HttpStatus.CONFLICT);
                    assertThat(failure.getCode()).isEqualTo("CAMPAIGN_NOT_ACTIVE");
                });
        assertSinglePostbackSpend(campaign, "950.00");
    }

    @Test
    @DisplayName("Un échec après réservation CPC annule le budget, le clic, la commission et l'événement après commit")
    void cpcFailureAfterReservationRollsBackWritesAndEventDelivery() {
        Campaign cpcCampaign = createCpcCampaign(new BigDecimal("50.00"), new BigDecimal("50.00"));
        Participation participation = createParticipation(cpcCampaign);
        campaignBudgetRepository.saveAndFlush(new CampaignBudget(
                cpcCampaign.getId(), new BigDecimal("50.00"), Instant.now()
        ));
        doThrow(new IllegalStateException("forced failure after CPC reservation"))
                .when(commissionRepository)
                .save(any(ma.youcode.affiliatelink.affiliate.internal.domain.Commission.class));

        assertThatThrownBy(() -> transactionTemplate.execute(status -> trackingService.registerClick(
                participation.getAffiliateCode(), "203.0.113.30"
        ))).isInstanceOf(IllegalStateException.class)
                .hasMessage("forced failure after CPC reservation");

        assertThat(campaignBudgetRepository.findById(cpcCampaign.getId()).orElseThrow().getRemainingBudget())
                .isEqualByComparingTo("50.00");
        assertThat(clickRepository.findAll())
                .filteredOn(click -> click.getCampaignId().equals(cpcCampaign.getId()))
                .isEmpty();
        assertThat(commissionRepository.findAll())
                .filteredOn(commission -> commission.getCampaignId().equals(cpcCampaign.getId()))
                .isEmpty();
        assertThat(applicationEvents.stream(BudgetExhausted.class))
                .extracting(BudgetExhausted::campaignId)
                .containsExactly(cpcCampaign.getId());
        assertThat(budgetEventProbe.delivered())
                .noneMatch(event -> event.campaignId().equals(cpcCampaign.getId()));
    }

    @Test
    @DisplayName("Une dépense attend la suspension et lit ensuite le statut suspendu")
    void spendingWaitsForSuspensionAndReadsTheCommittedStatus() throws Exception {
        CountDownLatch suspensionUpdated = new CountDownLatch(1);
        CountDownLatch releaseSuspension = new CountDownLatch(1);
        CountDownLatch spendAttempting = new CountDownLatch(1);
        AtomicInteger waitingBackendPid = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<?> suspension = executor.submit(() -> transactionTemplate.execute(status -> {
                adminProfileService.updateProfileStatus(
                        advertiser.getId(), new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED)
                );
                suspensionUpdated.countDown();
                awaitLatch(releaseSuspension);
                return null;
            }));
            assertThat(suspensionUpdated.await(5, TimeUnit.SECONDS)).isTrue();

            Future<Boolean> spending = executor.submit(() -> transactionTemplate.execute(status -> {
                waitingBackendPid.set(currentBackendPid());
                spendAttempting.countDown();
                return profileApi.lockAdvertiserAndIsActive(advertiser.getId());
            }));
            assertThat(spendAttempting.await(5, TimeUnit.SECONDS)).isTrue();
            awaitDatabaseBlock(waitingBackendPid.get());
            releaseSuspension.countDown();

            suspension.get(10, TimeUnit.SECONDS);
            assertThat(spending.get(10, TimeUnit.SECONDS)).isFalse();
        } finally {
            releaseSuspension.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("La suspension attend une dépense qui détient déjà le verrou du profil")
    void suspensionWaitsForSpendingToReleaseTheProfileLock() throws Exception {
        CountDownLatch profileLocked = new CountDownLatch(1);
        CountDownLatch releaseSpending = new CountDownLatch(1);
        CountDownLatch suspensionAttempting = new CountDownLatch(1);
        AtomicInteger waitingBackendPid = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<?> spending = executor.submit(() -> transactionTemplate.execute(status -> {
                assertThat(profileApi.lockAdvertiserAndIsActive(advertiser.getId())).isTrue();
                profileLocked.countDown();
                awaitLatch(releaseSpending);
                return null;
            }));
            assertThat(profileLocked.await(5, TimeUnit.SECONDS)).isTrue();

            Future<?> suspension = executor.submit(() -> transactionTemplate.execute(status -> {
                waitingBackendPid.set(currentBackendPid());
                suspensionAttempting.countDown();
                adminProfileService.updateProfileStatus(
                        advertiser.getId(), new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED)
                );
                return null;
            }));
            assertThat(suspensionAttempting.await(5, TimeUnit.SECONDS)).isTrue();
            awaitDatabaseBlock(waitingBackendPid.get());
            releaseSpending.countDown();

            spending.get(10, TimeUnit.SECONDS);
            suspension.get(10, TimeUnit.SECONDS);
            assertThat(profileApi.isActive(advertiser.getId())).isFalse();
        } finally {
            releaseSpending.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("Une dépense attend la pause et rafraîchit l'état de campagne déjà chargé")
    void spendingWaitsForPauseAndReadsTheCommittedCampaignStatus() throws Exception {
        CountDownLatch pauseUpdated = new CountDownLatch(1);
        CountDownLatch releasePause = new CountDownLatch(1);
        CountDownLatch campaignPreloaded = new CountDownLatch(1);
        CountDownLatch spendAttempting = new CountDownLatch(1);
        AtomicInteger waitingBackendPid = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<?> pause = executor.submit(() -> transactionTemplate.execute(status -> {
                campaignService.updateCampaignStatus(
                        campaign.getId(), new UpdateCampaignStatusRequest(CampaignStatus.PAUSED),
                        advertiser.getId()
                );
                pauseUpdated.countDown();
                awaitLatch(releasePause);
                return null;
            }));
            assertThat(pauseUpdated.await(5, TimeUnit.SECONDS)).isTrue();

            Future<CampaignStatus> spending = executor.submit(() -> transactionTemplate.execute(status -> {
                assertThat(offerApi.getCampaign(campaign.getId()).orElseThrow().status())
                        .isEqualTo(CampaignStatus.ACTIVE);
                campaignPreloaded.countDown();
                waitingBackendPid.set(currentBackendPid());
                spendAttempting.countDown();
                return offerApi.lockCampaignForUpdate(campaign.getId()).orElseThrow().status();
            }));
            assertThat(campaignPreloaded.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(spendAttempting.await(5, TimeUnit.SECONDS)).isTrue();
            awaitDatabaseBlock(waitingBackendPid.get());
            releasePause.countDown();

            pause.get(10, TimeUnit.SECONDS);
            assertThat(spending.get(10, TimeUnit.SECONDS)).isEqualTo(CampaignStatus.PAUSED);
        } finally {
            releasePause.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("La pause attend une dépense qui détient déjà le verrou de campagne")
    void pauseWaitsForSpendingToReleaseTheCampaignLock() throws Exception {
        CountDownLatch campaignLocked = new CountDownLatch(1);
        CountDownLatch releaseSpending = new CountDownLatch(1);
        CountDownLatch pauseAttempting = new CountDownLatch(1);
        AtomicInteger waitingBackendPid = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<?> spending = executor.submit(() -> transactionTemplate.execute(status -> {
                offerApi.lockCampaignForUpdate(campaign.getId()).orElseThrow();
                campaignLocked.countDown();
                awaitLatch(releaseSpending);
                return null;
            }));
            assertThat(campaignLocked.await(5, TimeUnit.SECONDS)).isTrue();

            Future<?> pause = executor.submit(() -> transactionTemplate.execute(status -> {
                waitingBackendPid.set(currentBackendPid());
                pauseAttempting.countDown();
                campaignService.updateCampaignStatus(
                        campaign.getId(), new UpdateCampaignStatusRequest(CampaignStatus.PAUSED),
                        advertiser.getId()
                );
                return null;
            }));
            assertThat(pauseAttempting.await(5, TimeUnit.SECONDS)).isTrue();
            awaitDatabaseBlock(waitingBackendPid.get());
            releaseSpending.countDown();

            spending.get(10, TimeUnit.SECONDS);
            pause.get(10, TimeUnit.SECONDS);
            assertThat(campaignRepository.findById(campaign.getId()).orElseThrow().getStatus())
                    .isEqualTo(CampaignStatus.PAUSED);
        } finally {
            releaseSpending.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("Deux activations concurrentes laissent au plus une campagne active par offre")
    void concurrentActivationsLeaveOnlyOneActiveCampaign() throws Exception {
        campaign.changeStatus(CampaignStatus.PAUSED);
        campaignRepository.saveAndFlush(campaign);
        Campaign secondCampaign = new Campaign(
                offre, "Second locking campaign",
                LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("1000.00"), PayoutModel.CPA_FIXED, new BigDecimal("50.00")
        );
        secondCampaign = campaignRepository.saveAndFlush(secondCampaign);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Campaign target = secondCampaign;
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> activateAfterBarrier(campaign.getId(), ready, start));
            Future<?> second = executor.submit(() -> activateAfterBarrier(target.getId(), ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }

        List<Campaign> offerCampaigns = campaignRepository.findByOffreId(offre.getId());
        assertThat(offerCampaigns).filteredOn(c -> c.getStatus() == CampaignStatus.ACTIVE).hasSize(1);
    }

    @ParameterizedTest
    @EnumSource(value = CampaignStatus.class, names = {"PAUSED", "ARCHIVED"})
    @DisplayName("Un nouveau join attend l'arrêt puis est refusé pour PAUSED et ARCHIVED")
    void participationJoinWaitsForCampaignStop(CampaignStatus stoppedStatus) throws Exception {
        CountDownLatch campaignStopped = new CountDownLatch(1);
        CountDownLatch releaseStop = new CountDownLatch(1);
        CountDownLatch joinAttempting = new CountDownLatch(1);
        AtomicInteger waitingBackendPid = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<?> stop = executor.submit(() -> transactionTemplate.execute(status -> {
                campaignService.updateCampaignStatus(
                        campaign.getId(), new UpdateCampaignStatusRequest(stoppedStatus), advertiser.getId()
                );
                campaignStopped.countDown();
                awaitLatch(releaseStop);
                return null;
            }));
            assertThat(campaignStopped.await(5, TimeUnit.SECONDS)).isTrue();

            Future<?> join = executor.submit(() -> transactionTemplate.execute(status -> {
                waitingBackendPid.set(currentBackendPid());
                joinAttempting.countDown();
                participationService.join(campaign.getId(), publisher.getId());
                return null;
            }));
            assertThat(joinAttempting.await(5, TimeUnit.SECONDS)).isTrue();
            awaitDatabaseBlock(waitingBackendPid.get());
            releaseStop.countDown();

            stop.get(10, TimeUnit.SECONDS);
            assertThatThrownBy(() -> join.get(10, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(ParticipationException.class);
        } finally {
            releaseStop.countDown();
            executor.shutdownNow();
        }

        assertThat(participationRepository.existsByPublisherIdAndCampaignId(publisher.getId(), campaign.getId()))
                .isFalse();
    }

    @Test
    @DisplayName("Deux postbacks identiques concurrents créent une seule conversion, commission et réservation")
    void concurrentIdenticalPostbacksAreIdempotent() throws Exception {
        Participation participation = participationRepository.saveAndFlush(
                new Participation(999L, campaign.getId(),
                        UUID.randomUUID().toString().replace("-", "").substring(0, 16))
        );
        UUID clickId = UUID.randomUUID();
        clickRepository.saveAndFlush(new Click(
                participation.getId(), campaign.getId(), advertiser.getId(),
                "0".repeat(64), clickId, true, Instant.now()
        ));
        CurrentUser user = new CurrentUser(
                advertiser.getId(), advertiser.getEmail(), "hash", Role.ADVERTISER, true
        );
        String orderId = "ORDER-" + UUID.randomUUID();
        PostbackRequest request = new PostbackRequest(clickId, orderId, ConversionType.SALE, null);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> first = executor.submit(() -> postbackAfterBarrier(user, request, ready, start));
            Future<Integer> second = executor.submit(() -> postbackAfterBarrier(user, request, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 200);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }

        Conversion conversion = conversionRepository
                .findByAdvertiserIdAndOrderId(advertiser.getId(), orderId)
                .orElseThrow();
        assertThat(commissionRepository.findByConversionId(conversion.getId())).isPresent();
        assertThat(campaignBudgetRepository.findById(campaign.getId()).orElseThrow().getRemainingBudget())
                .isEqualByComparingTo("950.00");
    }

    private Campaign createCpcCampaign(BigDecimal budget, BigDecimal payout) {
        Campaign cpcCampaign = new Campaign(
                offre,
                "Locking CPC campaign",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                budget,
                PayoutModel.CPC,
                payout
        );
        cpcCampaign.changeStatus(CampaignStatus.ACTIVE);
        return campaignRepository.saveAndFlush(cpcCampaign);
    }

    private Participation createParticipation(Campaign targetCampaign) {
        String affiliateCode = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return participationRepository.saveAndFlush(
                new Participation(publisher.getId(), targetCampaign.getId(), affiliateCode)
        );
    }

    private UUID createBillableClick(Participation participation, Campaign targetCampaign) {
        UUID clickId = UUID.randomUUID();
        clickRepository.saveAndFlush(new Click(
                participation.getId(),
                targetCampaign.getId(),
                advertiser.getId(),
                "0".repeat(64),
                clickId,
                true,
                Instant.now()
        ));
        return clickId;
    }

    private static PostbackRequest postback(UUID clickId, String orderId) {
        return new PostbackRequest(clickId, orderId, ConversionType.SALE, null);
    }

    private <T> Future<T> startSpendingTransactionAndHold(
            ExecutorService executor,
            Supplier<T> operation,
            CountDownLatch operationCompleted,
            CountDownLatch releaseTransaction) {
        return executor.submit(() -> transactionTemplate.execute(status -> {
            T result = operation.get();
            operationCompleted.countDown();
            awaitLatch(releaseTransaction);
            return result;
        }));
    }

    private Future<?> startStatusChange(
            ExecutorService executor,
            AtomicInteger backendPid,
            CountDownLatch attempting,
            Runnable operation) {
        return executor.submit(() -> transactionTemplate.execute(status -> {
            backendPid.set(currentBackendPid());
            attempting.countDown();
            operation.run();
            return null;
        }));
    }

    private void assertSingleCpcSpend(
            Campaign cpcCampaign,
            Participation participation,
            String expectedRemainingBudget) {
        List<Click> clicks = clickRepository.findAll().stream()
                .filter(click -> click.getCampaignId().equals(cpcCampaign.getId()))
                .toList();
        assertThat(clicks).singleElement().satisfies(click -> {
            assertThat(click.getParticipationId()).isEqualTo(participation.getId());
            assertThat(click.isBillable()).isTrue();
        });

        assertThat(commissionRepository.findAll())
                .filteredOn(commission -> commission.getCampaignId().equals(cpcCampaign.getId()))
                .singleElement()
                .satisfies(commission -> {
                    assertThat(commission.getClickId()).isEqualTo(clicks.get(0).getClickId());
                    assertThat(commission.getConversionId()).isNull();
                });
        assertThat(campaignBudgetRepository.findById(cpcCampaign.getId()).orElseThrow().getRemainingBudget())
                .isEqualByComparingTo(expectedRemainingBudget);
    }

    private void assertSinglePostbackSpend(Campaign targetCampaign, String expectedRemainingBudget) {
        assertThat(clickRepository.findAll())
                .filteredOn(click -> click.getCampaignId().equals(targetCampaign.getId()))
                .hasSize(1);
        List<Conversion> conversions = conversionRepository.findAll().stream()
                .filter(conversion -> conversion.getCampaignId().equals(targetCampaign.getId()))
                .toList();
        assertThat(conversions).hasSize(1);
        assertThat(commissionRepository.findAll())
                .filteredOn(commission -> commission.getCampaignId().equals(targetCampaign.getId()))
                .singleElement()
                .satisfies(commission ->
                        assertThat(commission.getConversionId()).isEqualTo(conversions.get(0).getId()));
        assertThat(campaignBudgetRepository.findById(targetCampaign.getId()).orElseThrow().getRemainingBudget())
                .isEqualByComparingTo(expectedRemainingBudget);
    }

    private void activateAfterBarrier(Long campaignId, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        awaitLatch(start);
        campaignService.updateCampaignStatus(
                campaignId, new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE), advertiser.getId()
        );
    }

    private int postbackAfterBarrier(CurrentUser user,
                                    PostbackRequest request,
                                    CountDownLatch ready,
                                    CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Le départ synchronisé des postbacks a expiré.");
        }
        return mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private int currentBackendPid() {
        return jdbcTemplate.queryForObject("SELECT pg_backend_pid()", Integer.class);
    }

    private void awaitDatabaseBlock(int backendPid) {
        org.awaitility.Awaitility.await()
                .atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(jdbcTemplate.queryForObject(
                        "SELECT cardinality(pg_blocking_pids(?))", Integer.class, backendPid
                )).isGreaterThan(0));
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Une barrière de synchronisation a expiré.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Le thread a été interrompu pendant une synchronisation.", exception);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class BudgetEventTestConfiguration {

        @Bean
        BudgetEventProbe budgetEventProbe() {
            return new BudgetEventProbe();
        }
    }

    static class BudgetEventProbe {

        private final List<BudgetExhausted> delivered = new CopyOnWriteArrayList<>();

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onBudgetExhausted(BudgetExhausted event) {
            delivered.add(event);
        }

        List<BudgetExhausted> delivered() {
            return List.copyOf(delivered);
        }

        void clear() {
            delivered.clear();
        }
    }
}
