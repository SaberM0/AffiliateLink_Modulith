package ma.youcode.affiliatelink.offer.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.dto.request.CreateCampaignRequest;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateOffreRequest;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import ma.youcode.affiliatelink.offer.repository.OffreRepository;
import ma.youcode.affiliatelink.offer.repository.TagRepository;
import ma.youcode.affiliatelink.profile.entity.Advertiser;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.repository.AdvertiserRepository;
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
import java.util.Set;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OffreControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OffreRepository offreRepository;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private AdvertiserRepository advertiserRepository;

    private Advertiser activeAdvertiser;
    private Advertiser pendingAdvertiser;

    @BeforeEach
    void setUp() {
        campaignRepository.deleteAll();
        offreRepository.deleteAll();
        tagRepository.deleteAll();
        advertiserRepository.deleteAll();

        // Créer un advertiser actif
        Advertiser a1 = new Advertiser("active.adv@test.com", "Active Brand", "Tech", "https://active.com");
        a1.changeStatus(ProfileStatus.ACTIVE);
        activeAdvertiser = advertiserRepository.save(a1);

        // Créer un advertiser en attente (PENDING)
        Advertiser a2 = new Advertiser("pending.adv@test.com", "Pending Brand", "Mode", "https://pending.com");
        pendingAdvertiser = advertiserRepository.save(a2);
    }

    @Test
    @DisplayName("POST /api/offres -> 201 Created : succès avec tags en minuscules dédupliqués")
    void createOffre_Success_ShouldReturn201() throws Exception {
        CreateOffreRequest request = new CreateOffreRequest(
                activeAdvertiser.getId(),
                "Smartphone Flagship 2026",
                "Le meilleur smartphone IA de l'année",
                "https://brand.com/flagship",
                Niche.TECH,
                Set.of("Smartphone", "IA", "tech")
        );

        mockMvc.perform(post("/api/offres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.title", is("Smartphone Flagship 2026")))
                .andExpect(jsonPath("$.niche", is("TECH")))
                .andExpect(jsonPath("$.tags", hasSize(3)))
                .andExpect(jsonPath("$.tags", containsInAnyOrder("smartphone", "ia", "tech")));
    }

    @Test
    @DisplayName("POST /api/offres -> 409 Conflict : refus si l'advertiser est au statut PENDING")
    void createOffre_PendingAdvertiser_ShouldReturn409() throws Exception {
        CreateOffreRequest request = new CreateOffreRequest(
                pendingAdvertiser.getId(),
                "Offre Invalide",
                "Description",
                "https://brand.com",
                Niche.LIFESTYLE,
                Set.of("mode")
        );

        mockMvc.perform(post("/api/offres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)));
    }

    @Test
    @DisplayName("POST /api/offres -> 409 Conflict : refus si l'advertiser est inexistant")
    void createOffre_NonExistentAdvertiser_ShouldReturn409() throws Exception {
        CreateOffreRequest request = new CreateOffreRequest(
                99999L,
                "Offre Inconnue",
                "Description",
                "https://brand.com",
                Niche.TECH,
                Set.of("tech")
        );

        mockMvc.perform(post("/api/offres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)));
    }

    @Test
    @DisplayName("POST /api/offres -> 400 Bad Request : données invalides (titre vide, URL manquante)")
    void createOffre_InvalidData_ShouldReturn400() throws Exception {
        String invalidJson = """
                {
                    "advertiserId": 1,
                    "title": "",
                    "landingUrl": "",
                    "niche": "TECH"
                }
                """;

        mockMvc.perform(post("/api/offres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)));
    }

    @Test
    @DisplayName("GET /api/offres -> 200 OK : recherche paginée et filtrée")
    void searchOffres_WithFilters_ShouldReturn200() throws Exception {
        Offre o1 = new Offre(activeAdvertiser.getId(), "Casque Audio Bluetooth", "Audio HD", "https://audio.com", Niche.TECH);
        Offre o2 = new Offre(activeAdvertiser.getId(), "Baskets Running", "Course", "https://run.com", Niche.SPORT);
        offreRepository.save(o1);
        offreRepository.save(o2);

        mockMvc.perform(get("/api/offres")
                        .param("niche", "TECH")
                        .param("keyword", "audio")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title", is("Casque Audio Bluetooth")));
    }

    @Test
    @DisplayName("GET /api/offres/{id} -> 200 OK : consultation détaillée avec campagnes")
    void getOffreById_Success_ShouldReturn200() throws Exception {
        Offre offre = new Offre(activeAdvertiser.getId(), "Montre Connectée", "GPS et Cardio", "https://watch.com", Niche.TECH);
        Offre saved = offreRepository.save(offre);

        mockMvc.perform(get("/api/offres/" + saved.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(saved.getId().intValue())))
                .andExpect(jsonPath("$.title", is("Montre Connectée")))
                .andExpect(jsonPath("$.campaigns", hasSize(0)));
    }

    @Test
    @DisplayName("GET /api/offres/{id} -> 404 Not Found : identifiant inexistant")
    void getOffreById_NotFound_ShouldReturn404() throws Exception {
        mockMvc.perform(get("/api/offres/88888"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status", is(404)));
    }

    @Test
    @DisplayName("PUT /api/offres/{id} -> 200 OK : modification de l'offre")
    void updateOffre_Success_ShouldReturn200() throws Exception {
        Offre offre = new Offre(activeAdvertiser.getId(), "Titre Initial", "Desc", "https://old.com", Niche.FOOD);
        Offre saved = offreRepository.save(offre);

        UpdateOffreRequest updateRequest = new UpdateOffreRequest(
                "Titre Modifié",
                "Nouvelle description",
                "https://new.com",
                Niche.FOOD,
                Set.of("bio", "gourmet")
        );

        mockMvc.perform(put("/api/offres/" + saved.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title", is("Titre Modifié")))
                .andExpect(jsonPath("$.landingUrl", is("https://new.com")))
                .andExpect(jsonPath("$.tags", hasSize(2)));
    }

    @Test
    @DisplayName("POST /api/offres/{id}/campaigns -> 201 Created : création d'une campagne en DRAFT")
    void createCampaign_Success_ShouldReturn201() throws Exception {
        Offre offre = new Offre(activeAdvertiser.getId(), "Offre Promo", "Desc", "https://promo.com", Niche.GAMING);
        Offre saved = offreRepository.save(offre);

        CreateCampaignRequest request = new CreateCampaignRequest(
                "Campagne Noël 2026",
                LocalDate.now(),
                LocalDate.now().plusDays(25),
                new BigDecimal("2500.00"),
                PayoutModel.CPC,
                new BigDecimal("0.75")
        );

        mockMvc.perform(post("/api/offres/" + saved.getId() + "/campaigns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.name", is("Campagne Noël 2026")))
                .andExpect(jsonPath("$.status", is("DRAFT")))
                .andExpect(jsonPath("$.budget", is(2500.00)))
                .andExpect(jsonPath("$.payoutModel", is("CPC")));
    }
}
