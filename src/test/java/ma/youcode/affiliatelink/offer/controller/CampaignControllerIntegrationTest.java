package ma.youcode.affiliatelink.offer.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.entity.Campaign;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import ma.youcode.affiliatelink.offer.repository.OffreRepository;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.Advertiser;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.repository.AdvertiserRepository;
import ma.youcode.affiliatelink.profile.service.AdminProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CampaignControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private OffreRepository offreRepository;

    @Autowired
    private AdvertiserRepository advertiserRepository;

    @Autowired
    private AdminProfileService adminProfileService;

    private Advertiser advertiser;
    private Offre offre;

    @BeforeEach
    void setUp() {
        campaignRepository.deleteAll();
        offreRepository.deleteAll();
        advertiserRepository.deleteAll();

        Advertiser adv = new Advertiser("corp@brand.com", "Corp", "Tech", "https://corp.com");
        adv.changeStatus(ProfileStatus.ACTIVE);
        advertiser = advertiserRepository.save(adv);

        Offre o = new Offre(advertiser.getId(), "Produit Vedette", "Description", "https://landing.com", Niche.TECH);
        offre = offreRepository.save(o);
    }

    @Test
    @DisplayName("PATCH /api/campaigns/{id}/status -> 204 No Content : activation réussie (DRAFT -> ACTIVE)")
    void updateCampaignStatus_DraftToActive_Success() throws Exception {
        Campaign campaign = new Campaign(
                offre, "Campagne 1",
                LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("500"), PayoutModel.CPC, new BigDecimal("0.50")
        );
        Campaign saved = campaignRepository.save(campaign);

        UpdateCampaignStatusRequest request = new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE);

        mockMvc.perform(patch("/api/campaigns/" + saved.getId() + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNoContent());

        Campaign updated = campaignRepository.findById(saved.getId()).orElseThrow();
        assertEquals(CampaignStatus.ACTIVE, updated.getStatus());
    }

    @Test
    @DisplayName("PATCH /api/campaigns/{id}/status -> 409 Conflict : transition illégale (DRAFT -> ENDED)")
    void updateCampaignStatus_IllegalTransition_ShouldReturn409() throws Exception {
        Campaign campaign = new Campaign(
                offre, "Campagne 1",
                LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("500"), PayoutModel.CPC, new BigDecimal("0.50")
        );
        Campaign saved = campaignRepository.save(campaign);

        UpdateCampaignStatusRequest request = new UpdateCampaignStatusRequest(CampaignStatus.ENDED);

        mockMvc.perform(patch("/api/campaigns/" + saved.getId() + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)));
    }

    @Test
    @DisplayName("Règle métier : une seule campagne active par offre (mise en pause automatique de l'ancienne)")
    void activateCampaign_ShouldAutomaticallyPauseConcurrentlyActiveCampaign() throws Exception {
        Campaign c1 = new Campaign(
                offre, "Campagne 1",
                LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("500"), PayoutModel.CPC, new BigDecimal("0.50")
        );
        c1.changeStatus(CampaignStatus.ACTIVE);
        c1 = campaignRepository.save(c1);

        Campaign c2 = new Campaign(
                offre, "Campagne 2",
                LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("800"), PayoutModel.CPL, new BigDecimal("5.00")
        );
        c2 = campaignRepository.save(c2);

        // Activer c2
        UpdateCampaignStatusRequest request = new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE);
        mockMvc.perform(patch("/api/campaigns/" + c2.getId() + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNoContent());

        Campaign c1Reloaded = campaignRepository.findById(c1.getId()).orElseThrow();
        Campaign c2Reloaded = campaignRepository.findById(c2.getId()).orElseThrow();

        // c1 doit être passée automatiquement à PAUSED
        assertEquals(CampaignStatus.PAUSED, c1Reloaded.getStatus());
        // c2 est maintenant ACTIVE
        assertEquals(CampaignStatus.ACTIVE, c2Reloaded.getStatus());
    }

    @Test
    @DisplayName("GET /api/campaigns?status=ACTIVE -> 200 OK : retourne les campagnes actives")
    void getActiveCampaigns_ShouldReturn200() throws Exception {
        Campaign c1 = new Campaign(
                offre, "Campagne Active",
                LocalDate.now(), LocalDate.now().plusDays(20),
                new BigDecimal("300"), PayoutModel.CPC, new BigDecimal("0.20")
        );
        c1.changeStatus(CampaignStatus.ACTIVE);
        campaignRepository.save(c1);

        Campaign c2 = new Campaign(
                offre, "Campagne Draft",
                LocalDate.now(), LocalDate.now().plusDays(20),
                new BigDecimal("300"), PayoutModel.CPC, new BigDecimal("0.20")
        );
        campaignRepository.save(c2);

        mockMvc.perform(get("/api/campaigns?status=ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name", is("Campagne Active")))
                .andExpect(jsonPath("$[0].status", is("ACTIVE")));
    }

    @Test
    @DisplayName("Événement Spring Modulith : quand un advertiser est suspendu, toutes ses campagnes passent en PAUSED")
    void whenAdvertiserIsSuspended_AllActiveCampaignsShouldBePaused() throws InterruptedException {
        Campaign c1 = new Campaign(
                offre, "Campagne de l'annonceur",
                LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("1000"), PayoutModel.CPC, new BigDecimal("0.50")
        );
        c1.changeStatus(CampaignStatus.ACTIVE);
        c1 = campaignRepository.save(c1);

        // Suspension de l'annonceur via le service admin du module profile
        adminProfileService.updateProfileStatus(advertiser.getId(), new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED));

        // Attente de l'exécution asynchrone du listener Spring Modulith (@ApplicationModuleListener)
        Campaign updatedCampaign = null;
        for (int i = 0; i < 30; i++) {
            Thread.sleep(100);
            updatedCampaign = campaignRepository.findById(c1.getId()).orElseThrow();
            if (updatedCampaign.getStatus() == CampaignStatus.PAUSED) {
                break;
            }
        }

        // Vérification que la campagne est passée à PAUSED via le listener d'événement
        assertEquals(CampaignStatus.PAUSED, updatedCampaign != null ? updatedCampaign.getStatus() : null);
    }
}
