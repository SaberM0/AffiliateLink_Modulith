package ma.youcode.affiliatelink.affiliate.internal.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import ma.youcode.affiliatelink.affiliate.api.ConversionType;
import ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ConversionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.web.PostbackRequest;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.event.BudgetExhausted;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.profile.ProfileApi;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class CommissionBudgetIT extends PostgresContainerSupport {

    private static final CurrentUser SALMA = new CurrentUser(10L, "salma@brand.ma", "pw", Role.ADVERTISER, true);

    @MockitoBean
    private OfferApi offerApi;

    @MockitoBean
    private ProfileApi profileApi;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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

    @Autowired
    private ApplicationEvents applicationEvents;

    @BeforeEach
    void clean() {
        commissionRepository.deleteAll();
        conversionRepository.deleteAll();
        clickRepository.deleteAll();
        participationRepository.deleteAll();
        campaignBudgetRepository.deleteAll();
    }

    @Test
    @DisplayName("Scénario 4.2 : campagne CPC à 400 MAD sur 1000 MAD -> 2 clics facturables et publication de BudgetExhausted")
    void shouldCreateCpcCommissionsAndPublishBudgetExhausted() throws Exception {
        Participation participation = participationRepository.save(new Participation(30L, 2L, "SERUMECLAT123456"));
        mockCampaign(new CampaignDto(
                2L, 1L, "Sérum éclat", null, null,
                new BigDecimal("1000.00"), PayoutModel.CPC, new BigDecimal("400.00"),
                CampaignStatus.ACTIVE, 10L, "https://brand.ma/serum"
        ));

        mockMvc.perform(get("/r/" + participation.getAffiliateCode()).header("X-Forwarded-For", "198.51.100.1"))
                .andExpect(status().isFound());
        mockMvc.perform(get("/r/" + participation.getAffiliateCode()).header("X-Forwarded-For", "198.51.100.1"))
                .andExpect(status().isFound());
        mockMvc.perform(get("/r/" + participation.getAffiliateCode()).header("X-Forwarded-For", "198.51.100.2"))
                .andExpect(status().isFound());

        List<Commission> commissions = commissionRepository.findAll();
        assertThat(commissions).hasSize(2);
        assertThat(commissions).allMatch(c -> c.getStatus() == CommissionStatus.EN_ATTENTE);
        CampaignBudget budget = campaignBudgetRepository.findById(2L).orElseThrow();
        assertThat(budget.getRemainingBudget()).isEqualByComparingTo("200.00");
        assertThat(budget.isExhausted()).isTrue();
        assertThat(applicationEvents.stream(BudgetExhausted.class))
                .extracting(BudgetExhausted::campaignId)
                .containsExactly(2L);
    }

    @Test
    @DisplayName("Scénario 4.3 : deux déclarations simultanées sur les 50 derniers MAD -> une 201, une 409, total exact")
    void shouldPreventBudgetOverrunOnConcurrentPostbacks() throws Exception {
        Participation participation = participationRepository.save(new Participation(30L, 1L, "CREMESOLAIRE1234"));
        UUID clickId = UUID.randomUUID();
        clickRepository.save(new Click(
                participation.getId(), 1L, 10L, "0".repeat(64), clickId, true, Instant.now()
        ));
        mockCampaign(new CampaignDto(
                1L, 1L, "Crème solaire", null, null,
                new BigDecimal("1000.00"), PayoutModel.CPA_FIXED, new BigDecimal("50.00"),
                CampaignStatus.ACTIVE, 10L, "https://brand.ma/solaire"
        ));

        CampaignBudget initial = new CampaignBudget(1L, new BigDecimal("1000.00"), Instant.now());
        initial.reserve(new BigDecimal("950.00"), Instant.now());
        campaignBudgetRepository.save(initial);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<Integer> task1 = () -> sendConcurrentPostback(clickId, "CMD-2001", ready, start);
        Callable<Integer> task2 = () -> sendConcurrentPostback(clickId, "CMD-2002", ready, start);

        Future<Integer> f1 = executor.submit(task1);
        Future<Integer> f2 = executor.submit(task2);
        ready.await();
        start.countDown();

        List<Integer> statuses = List.of(f1.get(), f2.get());
        executor.shutdown();

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(conversionRepository.count()).isEqualTo(1);
        assertThat(commissionRepository.count()).isEqualTo(1);
        assertThat(campaignBudgetRepository.findById(1L).orElseThrow().getRemainingBudget())
                .isEqualByComparingTo("0.00");
    }

    private int sendConcurrentPostback(UUID clickId,
                                       String orderId,
                                       CountDownLatch ready,
                                       CountDownLatch start) throws Exception {
        ready.countDown();
        start.await();
        return mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PostbackRequest(clickId, orderId, ConversionType.SALE, null))))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private void mockCampaign(CampaignDto campaign) {
        when(offerApi.getCampaign(campaign.id())).thenReturn(Optional.of(campaign));
        when(offerApi.lockCampaignForUpdate(campaign.id())).thenReturn(Optional.of(campaign));
        when(profileApi.lockAdvertiserAndIsActive(campaign.advertiserId())).thenReturn(true);
    }
}
