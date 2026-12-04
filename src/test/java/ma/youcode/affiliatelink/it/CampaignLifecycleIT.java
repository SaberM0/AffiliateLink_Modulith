package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.dto.request.CreateCampaignRequest;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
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
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CampaignLifecycleIT extends PostgresContainerSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Parcours complet authentifié : création d'une offre et de deux campagnes, activations successives")
    void shouldCreateOffreAndTwoCampaignsAndPauseFirstOnSecondActivation() throws Exception {
        // Given
        String adminToken = SecurityTestHelper.createAdminAndGetToken(
                mockMvc, objectMapper, adminRepository, passwordEncoder
        );
        var advertiser = SecurityTestHelper.registerActivateAndLoginAdvertiser(
                mockMvc, objectMapper, adminToken, "Brand Lifecycle"
        );
        Long offreId = createOffre(advertiser.id(), advertiser.accessToken());
        Long campaign1Id = createCampaign(offreId, advertiser.accessToken(), "Campagne Printemps");
        Long campaign2Id = createCampaign(offreId, advertiser.accessToken(), "Campagne Été");

        // When
        mockMvc.perform(patch("/api/campaigns/" + campaign1Id + "/status")
                        .header("Authorization", "Bearer " + advertiser.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE))))
                .andExpect(status().isNoContent());

        mockMvc.perform(patch("/api/campaigns/" + campaign2Id + "/status")
                        .header("Authorization", "Bearer " + advertiser.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE))))
                .andExpect(status().isNoContent());

        // Then
        MvcResult offreDetail = mockMvc.perform(get("/api/offres/" + offreId)
                        .header("Authorization", "Bearer " + advertiser.accessToken()))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode campaigns = objectMapper.readTree(offreDetail.getResponse().getContentAsString()).get("campaigns");
        assertThat(campaigns).hasSize(2);
        for (JsonNode campaign : campaigns) {
            long id = campaign.get("id").asLong();
            String status = campaign.get("status").asText();
            if (id == campaign1Id) {
                assertThat(status).isEqualTo("PAUSED");
            } else if (id == campaign2Id) {
                assertThat(status).isEqualTo("ACTIVE");
            }
        }
    }

    private Long createOffre(Long advertiserId, String token) throws Exception {
        CreateOffreRequest req = new CreateOffreRequest(
                advertiserId, "Offre Lifecycle", "Description complète", "https://offre.com",
                Niche.TECH, Set.of("Tech", "Promo")
        );
        MvcResult result = mockMvc.perform(post("/api/offres")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private Long createCampaign(Long offreId, String token, String name) throws Exception {
        CreateCampaignRequest req = new CreateCampaignRequest(
                name, LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("1500.00"), PayoutModel.CPC, new BigDecimal("0.45")
        );
        MvcResult result = mockMvc.perform(post("/api/offres/" + offreId + "/campaigns")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
}
