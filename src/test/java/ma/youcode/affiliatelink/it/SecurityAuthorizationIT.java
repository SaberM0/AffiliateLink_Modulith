package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.dto.request.CreateCampaignRequest;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateOffreRequest;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.repository.AdminRepository;
import ma.youcode.affiliatelink.security.dto.request.RegisterPublisherRequest;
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
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityAuthorizationIT extends PostgresContainerSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Contrôle strict des rôles et de la propriété des données (protection IDOR)")
    void shouldEnforceRoleMatrixAndOwnershipAcrossModules() throws Exception {
        // Given : un ADMIN, deux ADVERTISERs (A et B), et un PUBLISHER actifs
        String adminToken = SecurityTestHelper.createAdminAndGetToken(
                mockMvc, objectMapper, adminRepository, passwordEncoder
        );
        var advA = SecurityTestHelper.registerActivateAndLoginAdvertiser(mockMvc, objectMapper, adminToken, "Brand A");
        var advB = SecurityTestHelper.registerActivateAndLoginAdvertiser(mockMvc, objectMapper, adminToken, "Brand B");

        String pubEmail = "pub-" + UUID.randomUUID() + "@test.com";
        MvcResult pubRes = mockMvc.perform(post("/api/auth/register/publisher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterPublisherRequest(
                                pubEmail, "PubPass123!", "Youssef", "Tazi", Niche.TECH, "Bio", "Maroc"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        Long pubId = objectMapper.readTree(pubRes.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(patch("/api/admin/profiles/" + pubId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileStatusRequest(ProfileStatus.ACTIVE))))
                .andExpect(status().isNoContent());
        String pubToken = SecurityTestHelper.loginAndGetAccessToken(mockMvc, objectMapper, pubEmail, "PubPass123!");

        // 1. Faille IDOR signalée par le CTO : Advertiser A tente de créer une offre avec advertiserId = B -> 403
        CreateOffreRequest spoofedOffer = new CreateOffreRequest(
                advB.id(), "Offre Usurpée", "Desc", "https://hack.com", Niche.TECH, Set.of("tech")
        );
        mockMvc.perform(post("/api/offres")
                        .header("Authorization", "Bearer " + advA.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(spoofedOffer)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // 2. Advertiser A crée légitimement son offre et sa campagne -> 201
        MvcResult offerRes = mockMvc.perform(post("/api/offres")
                        .header("Authorization", "Bearer " + advA.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOffreRequest(
                                advA.id(), "Offre Brand A", "Desc", "https://branda.com", Niche.TECH, Set.of("tech")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        Long offerAId = objectMapper.readTree(offerRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult campaignRes = mockMvc.perform(post("/api/offres/" + offerAId + "/campaigns")
                        .header("Authorization", "Bearer " + advA.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateCampaignRequest(
                                "Campagne Brand A", LocalDate.now(), LocalDate.now().plusDays(15),
                                new BigDecimal("1000"), PayoutModel.CPC, new BigDecimal("0.30")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        Long campaignAId = objectMapper.readTree(campaignRes.getResponse().getContentAsString()).get("id").asLong();

        // 3. Advertiser B tente de modifier l'offre A, créer une campagne sur A, ou activer la campagne A -> 403
        mockMvc.perform(put("/api/offres/" + offerAId)
                        .header("Authorization", "Bearer " + advB.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateOffreRequest(
                                "Piraté", "Desc", "https://hack.com", Niche.TECH, Set.of()
                        ))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/offres/" + offerAId + "/campaigns")
                        .header("Authorization", "Bearer " + advB.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateCampaignRequest(
                                "Campagne B sur A", LocalDate.now(), LocalDate.now().plusDays(15),
                                new BigDecimal("500"), PayoutModel.CPC, new BigDecimal("0.20")
                        ))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/campaigns/" + campaignAId + "/status")
                        .header("Authorization", "Bearer " + advB.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE))))
                .andExpect(status().isForbidden());

        // 4. Rôles : PUBLISHER ne peut pas créer d'offre ni suspendre un compte -> 403 ; peut consulter offres -> 200
        mockMvc.perform(post("/api/offres")
                        .header("Authorization", "Bearer " + pubToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOffreRequest(
                                pubId, "Offre Pub", "Desc", "https://pub.com", Niche.TECH, Set.of()
                        ))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/admin/profiles/" + advA.id() + "/status")
                        .header("Authorization", "Bearer " + pubToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/publishers")
                        .header("Authorization", "Bearer " + pubToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/publishers/" + pubId)
                        .header("Authorization", "Bearer " + pubToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/offres")
                        .header("Authorization", "Bearer " + pubToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/campaigns")
                        .header("Authorization", "Bearer " + pubToken))
                .andExpect(status().isOk());

        // 5. ADMIN ne peut pas créer d'offre métier -> 403
        mockMvc.perform(post("/api/offres")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOffreRequest(
                                advA.id(), "Offre Admin", "Desc", "https://admin.com", Niche.TECH, Set.of()
                        ))))
                .andExpect(status().isForbidden());
    }
}
