package ma.youcode.affiliatelink.affiliate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Role;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ParticipationControllerIT extends PostgresContainerSupport {

    private static final CurrentUser PUBLISHER_1 =
            new CurrentUser(1L, "amine@test.com", "pw", Role.PUBLISHER, true);
    private static final CurrentUser ADVERTISER_1 =
            new CurrentUser(1L, "salma@test.com", "pw", Role.ADVERTISER, true);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ParticipationRepository participationRepository;

    @MockitoBean
    private ProfileApi profileApi;

    @MockitoBean
    private OfferApi offerApi;

    @BeforeEach
    void cleanParticipations() {
        participationRepository.deleteAll();
    }

    @Test
    @DisplayName("POST /api/v1/campaigns/{id}/participations -> 201 avec le code affilié")
    void shouldJoinActiveCampaign() throws Exception {
        when(profileApi.isActive(1L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(1L)).thenReturn(Optional.of(campaign(1L, true)));

        MvcResult result = mockMvc.perform(post("/api/v1/campaigns/1/participations")
                        .with(user(PUBLISHER_1)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(response.hasNonNull("participationId")).isTrue();
        assertThat(response.path("affiliateCode").asText()).matches("[A-Za-z0-9]{16}");
        assertThat(response.path("affiliateUrl").asText()).startsWith("/r/");
        assertThat(participationRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("POST /api/v1/campaigns/{id}/participations sans authentification -> 401")
    void shouldRejectUnauthenticated() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/1/participations"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/v1/campaigns/{id}/participations par ADVERTISER -> 403")
    void shouldRejectAdvertiser() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/1/participations")
                        .with(user(ADVERTISER_1)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Publisher inactif -> 409 PUBLISHER_NOT_ACTIVE")
    void shouldRejectInactivePublisher() throws Exception {
        when(profileApi.isActive(1L)).thenReturn(false);

        mockMvc.perform(post("/api/v1/campaigns/1/participations")
                        .with(user(PUBLISHER_1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PUBLISHER_NOT_ACTIVE"));

        assertThat(participationRepository.count()).isZero();
    }

    @Test
    @DisplayName("Campagne inactive -> 409 CAMPAIGN_NOT_ACTIVE")
    void shouldRejectInactiveCampaign() throws Exception {
        when(profileApi.isActive(1L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(1L)).thenReturn(Optional.of(campaign(1L, false)));

        mockMvc.perform(post("/api/v1/campaigns/1/participations")
                        .with(user(PUBLISHER_1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAMPAIGN_NOT_ACTIVE"));

        assertThat(participationRepository.count()).isZero();
    }

    @Test
    @DisplayName("Campagne inexistante -> 404 CAMPAIGN_NOT_FOUND")
    void shouldRejectMissingCampaign() throws Exception {
        when(profileApi.isActive(1L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(99L)).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/v1/campaigns/99/participations")
                        .with(user(PUBLISHER_1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAMPAIGN_NOT_FOUND"));

        assertThat(participationRepository.count()).isZero();
    }

    @Test
    @DisplayName("Participation existante -> 409 ALREADY_PARTICIPATING")
    void shouldRejectDuplicateParticipation() throws Exception {
        participationRepository.save(new Participation(1L, 1L, "ExistingCode1234"));
        when(profileApi.isActive(1L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(1L)).thenReturn(Optional.of(campaign(1L, true)));

        mockMvc.perform(post("/api/v1/campaigns/1/participations")
                        .with(user(PUBLISHER_1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_PARTICIPATING"));

        assertThat(participationRepository.count()).isEqualTo(1);
    }

    private static CampaignDto campaign(Long id, boolean isActive) {
        return new CampaignDto(
                id,
                10L,
                "Crème solaire",
                null,
                null,
                new BigDecimal("1000.00"),
                PayoutModel.CPA_FIXED,
                new BigDecimal("50.00"),
                isActive ? CampaignStatus.ACTIVE : CampaignStatus.PAUSED,
                1L,
                "https://brand.ma/solaire"
        );
    }
}
