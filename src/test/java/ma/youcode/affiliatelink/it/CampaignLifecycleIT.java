package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.JsonNode;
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
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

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

    @Test
    @DisplayName("Parcours complet : création d'une offre et de deux campagnes, activations successives")
    void shouldCreateOffreAndTwoCampaignsAndPauseFirstOnSecondActivation() throws Exception {
        // Given : un advertiser actif, une offre et deux campagnes en DRAFT
        Long advertiserId = createActiveAdvertiser();
        Long offreId = createOffre(advertiserId);
        Long campaign1Id = createCampaign(offreId, "Campagne Printemps");
        Long campaign2Id = createCampaign(offreId, "Campagne Été");

        // When : activation de la première campagne, puis activation de la seconde
        mockMvc.perform(patch("/api/campaigns/" + campaign1Id + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE))))
                .andExpect(status().isNoContent());

        mockMvc.perform(patch("/api/campaigns/" + campaign2Id + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE))))
                .andExpect(status().isNoContent());

        // Then : la campagne 1 est passée en PAUSED et la campagne 2 est ACTIVE
        MvcResult offreDetail = mockMvc.perform(get("/api/offres/" + offreId))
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

    private Long createActiveAdvertiser() throws Exception {
        CreateAdvertiserRequest req = new CreateAdvertiserRequest(
                "adv-" + UUID.randomUUID() + "@brand.com", "Brand Lifecycle", "Tech", "https://lifecycle.com"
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
                advertiserId, "Offre Lifecycle", "Description complète", "https://offre.com",
                Niche.TECH, Set.of("Tech", "Promo")
        );
        MvcResult result = mockMvc.perform(post("/api/offres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private Long createCampaign(Long offreId, String name) throws Exception {
        CreateCampaignRequest req = new CreateCampaignRequest(
                name, LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("1500.00"), PayoutModel.CPC, new BigDecimal("0.45")
        );
        MvcResult result = mockMvc.perform(post("/api/offres/" + offreId + "/campaigns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
}
