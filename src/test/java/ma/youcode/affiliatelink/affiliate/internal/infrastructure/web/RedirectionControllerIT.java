package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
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
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class RedirectionControllerIT extends PostgresContainerSupport {

    private static final String AFFILIATE_CODE = "TESTCODE12345678";
    private static final String DESTINATION_URL = "https://brand.ma/solaire";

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
    private CommissionRepository commissionRepository;

    @Autowired
    private CampaignBudgetRepository campaignBudgetRepository;

    @Autowired
    private ApplicationEvents applicationEvents;

    @BeforeEach
    void cleanRepositories() {
        commissionRepository.deleteAll();
        clickRepository.deleteAll();
        participationRepository.deleteAll();
        campaignBudgetRepository.deleteAll();
    }

    @Test
    @DisplayName("Scénario 2.1 : redirige en 302 avec aff_click_id et enregistre un clic facturable avec IP hachée")
    void shouldRedirectAndPersistBillableClick() throws Exception {
        Participation participation = createParticipation();
        mockCampaign(participation.getCampaignId(), CampaignStatus.ACTIVE);

        MvcResult result = mockMvc.perform(get("/r/" + AFFILIATE_CODE)
                        .header("X-Forwarded-For", "203.0.113.5"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION,
                        org.hamcrest.Matchers.startsWith(DESTINATION_URL + "?aff_click_id=")))
                .andReturn();

        Click saved = clickFromRedirect(result);
        assertThat(saved.isBillable()).isTrue();
        assertThat(saved.getIpHash()).hasSize(64).doesNotContain("203.0.113.5");
    }

    @Test
    @DisplayName("Scénario 2.1 : code inexistant -> 404 sans clic enregistré")
    void shouldReturnNotFoundForUnknownAffiliateCode() throws Exception {
        MvcResult result = mockMvc.perform(get("/r/UNKNOWN"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARTICIPATION_NOT_FOUND"))
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(response.path("status").asInt()).isEqualTo(404);
        assertThat(clickRepository.count()).isZero();
    }

    @Test
    @DisplayName("Scénario 2.2 : un clic répété dans les 10 minutes est non facturable")
    void shouldMarkRepeatedClickAsNonBillableWithinTenMinutes() throws Exception {
        Participation participation = createParticipation();
        mockCampaign(participation.getCampaignId(), CampaignStatus.ACTIVE);

        MvcResult firstResponse = mockMvc.perform(get("/r/" + AFFILIATE_CODE)
                        .header("X-Forwarded-For", "203.0.113.5, 198.51.100.8"))
                .andExpect(status().isFound())
                .andReturn();
        MvcResult secondResponse = mockMvc.perform(get("/r/" + AFFILIATE_CODE)
                        .header("X-Forwarded-For", "203.0.113.5, 198.51.100.8"))
                .andExpect(status().isFound())
                .andReturn();

        Click firstClick = clickFromRedirect(firstResponse);
        Click secondClick = clickFromRedirect(secondResponse);
        assertThat(clickRepository.count()).isEqualTo(2);
        assertThat(firstClick.isBillable()).isTrue();
        assertThat(secondClick.isBillable()).isFalse();
        assertThat(firstClick.getClickId()).isNotEqualTo(secondClick.getClickId());
    }

    @Test
    @DisplayName("Une campagne en pause ne redirige plus -> 404")
    void shouldReturn404WhenCampaignIsPaused() throws Exception {
        Participation participation = createParticipation();
        mockCampaign(participation.getCampaignId(), CampaignStatus.PAUSED);

        mockMvc.perform(get("/r/" + AFFILIATE_CODE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAMPAIGN_NOT_ACTIVE"));
        assertThat(clickRepository.count()).isZero();
    }

    private Participation createParticipation() {
        return participationRepository.save(new Participation(1L, 1L, AFFILIATE_CODE));
    }

    private void mockCampaign(Long campaignId, CampaignStatus status) {
        when(offerApi.getCampaign(campaignId)).thenReturn(Optional.of(new CampaignDto(
                campaignId,
                1L,
                "Crème solaire",
                null,
                null,
                new BigDecimal("1000"),
                PayoutModel.CPA_FIXED,
                new BigDecimal("50"),
                status,
                1L,
                DESTINATION_URL
        )));
        when(offerApi.lockCampaignForUpdate(campaignId)).thenReturn(Optional.of(new CampaignDto(
                campaignId,
                1L,
                "Crème solaire",
                null,
                null,
                new BigDecimal("1000"),
                PayoutModel.CPA_FIXED,
                new BigDecimal("50"),
                status,
                1L,
                DESTINATION_URL
        )));
        when(profileApi.lockAdvertiserAndIsActive(1L)).thenReturn(true);
    }

    @Test
    @DisplayName("Advertiser suspendu : refuse la redirection sans enregistrer de clic")
    void shouldRejectRedirectForSuspendedAdvertiser() throws Exception {
        createParticipation();
        mockCampaign(1L, CampaignStatus.ACTIVE);
        when(profileApi.lockAdvertiserAndIsActive(1L)).thenReturn(false);

        mockMvc.perform(get("/r/" + AFFILIATE_CODE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ADVERTISER_NOT_ACTIVE"));

        assertThat(clickRepository.count()).isZero();
        assertThat(campaignBudgetRepository.count()).isZero();
        assertThat(commissionRepository.count()).isZero();
    }

    @Test
    @DisplayName("Budget CPC insuffisant : redirection conservée avec clic non facturable")
    void shouldRedirectAndPersistNonBillableClickWhenCpcBudgetIsInsufficient() throws Exception {
        createParticipation();
        campaignBudgetRepository.save(new ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget(
                1L, BigDecimal.ONE, Instant.now()
        ));
        when(offerApi.getCampaign(1L)).thenReturn(Optional.of(cpcCampaign()));
        when(offerApi.lockCampaignForUpdate(1L)).thenReturn(Optional.of(cpcCampaign()));
        when(profileApi.lockAdvertiserAndIsActive(1L)).thenReturn(true);

        MvcResult result = mockMvc.perform(get("/r/" + AFFILIATE_CODE))
                .andExpect(status().isFound())
                .andReturn();

        Click click = clickFromRedirect(result);
        assertThat(click.isBillable()).isFalse();
        assertThat(commissionRepository.count()).isZero();
        var budget = campaignBudgetRepository.findById(1L).orElseThrow();
        assertThat(budget.isExhausted()).isTrue();
        assertThat(budget.getRemainingBudget()).isEqualByComparingTo("1.00");
        assertThat(applicationEvents.stream(BudgetExhausted.class))
                .extracting(BudgetExhausted::campaignId)
                .containsExactly(1L);
    }

    private CampaignDto cpcCampaign() {
        return new CampaignDto(
                1L, 1L, "CPC campaign", null, null,
                new BigDecimal("1000"), PayoutModel.CPC, new BigDecimal("50"),
                CampaignStatus.ACTIVE, 1L, DESTINATION_URL
        );
    }

    private Click clickFromRedirect(MvcResult response) {
        String location = response.getResponse().getHeader(HttpHeaders.LOCATION);
        assertThat(location).isNotNull();
        String clickId = location.substring(location.indexOf("?aff_click_id=") + "?aff_click_id=".length());
        return clickRepository.findByClickId(UUID.fromString(clickId)).orElseThrow();
    }
}
