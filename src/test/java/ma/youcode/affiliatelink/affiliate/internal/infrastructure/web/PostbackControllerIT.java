package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.api.ConversionType;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ConversionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Role;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PostbackControllerIT extends PostgresContainerSupport {

    private static final CurrentUser SALMA = new CurrentUser(10L, "salma@brand.ma", "pw", Role.ADVERTISER, true);
    private static final CurrentUser KARIM = new CurrentUser(20L, "karim@brand.ma", "pw", Role.ADVERTISER, true);
    private static final CurrentUser AMINE = new CurrentUser(30L, "amine@pub.ma", "pw", Role.PUBLISHER, true);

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
    private ConversionRepository conversionRepository;

    @Autowired
    private CommissionRepository commissionRepository;

    @Autowired
    private CampaignBudgetRepository campaignBudgetRepository;

    @BeforeEach
    void clean() {
        commissionRepository.deleteAll();
        conversionRepository.deleteAll();
        clickRepository.deleteAll();
        participationRepository.deleteAll();
        campaignBudgetRepository.deleteAll();
    }

    @Test
    @DisplayName("Scénarios 3.1 & 3.2 : déclaration de vente puis ré-envoi idempotent")
    void shouldCreateConversionAndHandleIdempotentReplay() throws Exception {
        Participation participation = participationRepository.save(new Participation(30L, 1L, "SALMA12345678901"));
        UUID clickId = UUID.randomUUID();
        clickRepository.save(new Click(
                participation.getId(), 1L, 10L, "0".repeat(64), clickId, true, Instant.now()
        ));
        mockCampaign(1L, 10L, PayoutModel.CPA_FIXED);

        PostbackRequest request = new PostbackRequest(clickId, "CMD-1001", ConversionType.SALE, null);

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value("CMD-1001"));

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value("CMD-1001"));

        assertThat(conversionRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Scénario 3.3 : contrôles de propriété, fenêtre 30 jours, type et rôle")
    void shouldEnforceAllPostbackRejectionRules() throws Exception {
        Participation pSalma = participationRepository.save(new Participation(30L, 1L, "SALMA12345678902"));
        Participation pKarim = participationRepository.save(new Participation(30L, 2L, "KARIM12345678902"));

        UUID salmaRecentClick = UUID.randomUUID();
        UUID salmaOldClick = UUID.randomUUID();
        UUID karimClick = UUID.randomUUID();

        clickRepository.save(new Click(pSalma.getId(), 1L, 10L, "0".repeat(64), salmaRecentClick, true, Instant.now()));
        clickRepository.save(new Click(pSalma.getId(), 1L, 10L, "0".repeat(64), salmaOldClick, true, Instant.now().minus(31, ChronoUnit.DAYS)));
        clickRepository.save(new Click(pKarim.getId(), 2L, 20L, "0".repeat(64), karimClick, true, Instant.now()));

        mockCampaign(1L, 10L, PayoutModel.CPA_FIXED);
        mockCampaign(2L, 20L, PayoutModel.CPA_FIXED);

        mockMvc.perform(post("/api/v1/postbacks").with(user(SALMA)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(UUID.randomUUID(), "CMD-404", ConversionType.SALE, null))))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/postbacks").with(user(SALMA)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(karimClick, "CMD-403", ConversionType.SALE, null))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/postbacks").with(user(SALMA)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(salmaOldClick, "CMD-OLD", ConversionType.SALE, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ATTRIBUTION_WINDOW_EXPIRED"));

        mockMvc.perform(post("/api/v1/postbacks").with(user(SALMA)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(salmaRecentClick, "CMD-TYPE", ConversionType.LEAD, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INCOMPATIBLE_CONVERSION_TYPE"));

        mockMvc.perform(post("/api/v1/postbacks").with(user(AMINE)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(salmaRecentClick, "CMD-PUB", ConversionType.SALE, null))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/postbacks").with(user(KARIM)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(karimClick, "CMD-KARIM", ConversionType.SALE, null))))
                .andExpect(status().isCreated());

        assertThat(conversionRepository.count()).isEqualTo(1);
    }

    private void mockCampaign(Long campaignId, Long advertiserId, PayoutModel model) {
        when(offerApi.getCampaign(campaignId)).thenReturn(Optional.of(new CampaignDto(
                campaignId, 1L, "Campagne", null, null,
                new BigDecimal("1000"), model, new BigDecimal("50"),
                CampaignStatus.ACTIVE, advertiserId, "https://brand.ma"
        )));
    }
}
