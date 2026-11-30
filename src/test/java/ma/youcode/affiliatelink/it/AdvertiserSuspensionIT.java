package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.dto.request.CreateCampaignRequest;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.profile.dto.request.CreateAdvertiserRequest;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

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

    @Test
    @DisplayName("Suspension d'un advertiser et mise en pause asynchrone de ses campagnes actives")
    void shouldPauseActiveCampaignsWhenAdvertiserIsSuspended() throws Exception {
        // Given : un advertiser actif possédant une offre et une campagne active
        Long advertiserId = createActiveAdvertiser();
        Long offreId = createOffre(advertiserId);
        Long campaignId = createActiveCampaign(offreId);

        // When : l'admin suspend le compte de l'advertiser
        mockMvc.perform(patch("/api/admin/profiles/" + advertiserId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED))))
                .andExpect(status().isNoContent());

        // Then : l'événement ProfileSuspended est traité et la campagne passe en PAUSED
        await().atMost(Duration.ofSeconds(5))
                .pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> mockMvc.perform(get("/api/offres/" + offreId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.campaigns[0].id").value(campaignId))
                        .andExpect(jsonPath("$.campaigns[0].status").value("PAUSED")));
    }

    private Long createActiveAdvertiser() throws Exception {
        CreateAdvertiserRequest req = new CreateAdvertiserRequest(
                "susp-" + UUID.randomUUID() + "@brand.com", "Brand Suspend", "Finance", "https://suspend.com"
        );
        MvcResult result = mockMvc.perform(post("/api/advertisers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        Long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(patch("/api/admin/profiles/" + id + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileStatusRequest(ProfileStatus.ACTIVE))))
                .andExpect(status().isNoContent());
        return id;
    }

    private Long createOffre(Long advertiserId) throws Exception {
        CreateOffreRequest req = new CreateOffreRequest(
                advertiserId, "Offre Suspend", "Description", "https://suspend.com/offre",
                Niche.TECH, Set.of("finance")
        );
        MvcResult result = mockMvc.perform(post("/api/offres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private Long createActiveCampaign(Long offreId) throws Exception {
        CreateCampaignRequest req = new CreateCampaignRequest(
                "Campagne Active", LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("2000.00"), PayoutModel.CPL, new BigDecimal("10.00")
        );
        MvcResult result = mockMvc.perform(post("/api/offres/" + offreId + "/campaigns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        Long campaignId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(patch("/api/campaigns/" + campaignId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE))))
                .andExpect(status().isNoContent());
        return campaignId;
    }
}
