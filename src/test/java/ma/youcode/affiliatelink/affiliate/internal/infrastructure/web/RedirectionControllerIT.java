package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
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

    private static final String AFFILIATE_CODE = "TESTCODE1234567";
    private static final String DESTINATION_URL = "https://brand.com";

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

    @BeforeEach
    void cleanRepositories() {
        participationRepository.deleteAll();
        clickRepository.deleteAll();
    }

    @Test
    void shouldRedirectAndPersistBillableClick() throws Exception {
        Participation participation = createParticipation();
        mockActiveCampaign(participation.getCampaignId());

        mockMvc.perform(get("/r/" + AFFILIATE_CODE))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION,
                        org.hamcrest.Matchers.containsString("?aff_click_id=")));

        assertThat(clickRepository.findAll())
                .singleElement()
                .extracting(Click::isBillable)
                .isEqualTo(true);
    }

    @Test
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
    void shouldMarkRepeatedClickAsNonBillableWithinTenMinutes() throws Exception {
        Participation participation = createParticipation();
        mockActiveCampaign(participation.getCampaignId());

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
    }

    private Participation createParticipation() {
        return participationRepository.save(new Participation(1L, 1L, AFFILIATE_CODE));
    }

    private void mockActiveCampaign(Long campaignId) {
        when(offerApi.getCampaign(campaignId)).thenReturn(java.util.Optional.of(new CampaignDto(
                campaignId,
                1L,
                "Test campaign",
                null,
                null,
                new BigDecimal("1000"),
                PayoutModel.CPC,
                new BigDecimal("1"),
                CampaignStatus.ACTIVE,
                1L,
                DESTINATION_URL
        )));
    }

    private Click clickFromRedirect(MvcResult response) throws Exception {
        String location = response.getResponse().getHeader(HttpHeaders.LOCATION);
        assertThat(location).isNotNull();
        String clickId = location.substring(location.indexOf("?aff_click_id=") + "?aff_click_id=".length());
        return clickRepository.findByClickId(UUID.fromString(clickId)).orElseThrow();
    }
}
