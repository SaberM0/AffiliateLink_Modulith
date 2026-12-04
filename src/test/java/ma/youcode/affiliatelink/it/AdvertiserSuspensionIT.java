package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.dto.request.CreateCampaignRequest;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.repository.AdminRepository;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Set;

import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdvertiserSuspensionIT extends PostgresContainerSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Suspension d'un advertiser par ADMIN met ses campagnes actives en PAUSED")
    void shouldPauseActiveCampaignsWhenAdvertiserIsSuspended() throws Exception {
        // Given
        String adminToken = SecurityTestHelper.createAdminAndGetToken(
                mockMvc, objectMapper, adminRepository, passwordEncoder
        );
        var advertiser = SecurityTestHelper.registerActivateAndLoginAdvertiser(
                mockMvc, objectMapper, adminToken, "Brand Suspend"
        );
        Long offreId = createOffre(advertiser.id(), advertiser.accessToken());
        Long campaignId = createActiveCampaign(offreId, advertiser.accessToken());

        // When
        mockMvc.perform(patch("/api/admin/profiles/" + advertiser.id() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED))))
                .andExpect(status().isNoContent());

        // Then
        await().atMost(Duration.ofSeconds(5))
                .pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> mockMvc.perform(get("/api/offres/" + offreId)
                                .header("Authorization", "Bearer " + adminToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.campaigns[0].id").value(campaignId))
                        .andExpect(jsonPath("$.campaigns[0].status").value("PAUSED")));
    }

    private Long createOffre(Long advertiserId, String token) throws Exception {
        CreateOffreRequest req = new CreateOffreRequest(
                advertiserId, "Offre Suspend", "Description", "https://suspend.com/offre",
                Niche.TECH, Set.of("finance")
        );
        MvcResult result = mockMvc.perform(post("/api/offres")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private Long createActiveCampaign(Long offreId, String token) throws Exception {
        CreateCampaignRequest req = new CreateCampaignRequest(
                "Campagne Active", LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("2000.00"), PayoutModel.CPL, new BigDecimal("10.00")
        );
        MvcResult result = mockMvc.perform(post("/api/offres/" + offreId + "/campaigns")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        Long campaignId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(patch("/api/campaigns/" + campaignId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE))))
                .andExpect(status().isNoContent());
        return campaignId;
    }
}
