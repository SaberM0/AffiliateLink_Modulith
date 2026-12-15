package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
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
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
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
class RedirectionControllerIT extends PostgresContainerSupport {

    private static final String AFFILIATE_CODE = "TESTCODE12345678";
    private static final String DESTINATION_URL = "https://brand.ma/solaire";

    @MockitoBean
    private OfferApi offerApi;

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
    }

    private Click clickFromRedirect(MvcResult response) {
        String location = response.getResponse().getHeader(HttpHeaders.LOCATION);
        assertThat(location).isNotNull();
        String clickId = location.substring(location.indexOf("?aff_click_id=") + "?aff_click_id=".length());
        return clickRepository.findByClickId(UUID.fromString(clickId)).orElseThrow();
    }
}
