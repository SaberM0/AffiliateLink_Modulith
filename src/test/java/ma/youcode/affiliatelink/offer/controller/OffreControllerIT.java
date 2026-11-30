package ma.youcode.affiliatelink.offer.controller;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.offer.dto.response.CampaignResponse;
import ma.youcode.affiliatelink.offer.dto.response.OffreDetailResponse;
import ma.youcode.affiliatelink.offer.dto.response.OffreResponse;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.service.CampaignService;
import ma.youcode.affiliatelink.offer.service.OffreService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OffreController.class)
@Import(GlobalExceptionHandler.class)
class OffreControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OffreService offreService;

    @MockBean
    private CampaignService campaignService;

    @Test
    @DisplayName("POST /api/offres -> 201 Created lors de la création d'une offre")
    void shouldReturn201WhenOffreIsCreated() throws Exception {
        // Given
        when(offreService.createOffre(any())).thenReturn(new OffreResponse(
                1L, 2L, "Smartphone Flagship", "Desc", "https://brand.com",
                Niche.TECH, Instant.now(), Set.of("ia", "tech")
        ));

        // When / Then
        mockMvc.perform(post("/api/offres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "advertiserId": 2,
                                    "title": "Smartphone Flagship",
                                    "description": "Desc",
                                    "landingUrl": "https://brand.com",
                                    "niche": "TECH",
                                    "tags": ["IA", "tech"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.title").value("Smartphone Flagship"));
    }

    @Test
    @DisplayName("POST /api/offres -> 400 Bad Request avec ProblemDetail complet")
    void shouldReturn400ProblemDetailWhenPayloadIsInvalid() throws Exception {
        // Given / When / Then
        mockMvc.perform(post("/api/offres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "advertiserId": 1,
                                    "title": "",
                                    "landingUrl": "",
                                    "niche": "TECH"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.instance").value("/api/offres"))
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @DisplayName("GET /api/offres?niche=INVALIDE -> 400 Bad Request avec ProblemDetail")
    void shouldReturn400ProblemDetailWhenQueryParamIsInvalid() throws Exception {
        // Given / When / Then
        mockMvc.perform(get("/api/offres").param("niche", "INEXISTANTE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.instance").value("/api/offres"));
    }

    @Test
    @DisplayName("GET /api/offres -> 200 OK avec résultats paginés")
    void shouldReturn200WhenSearchingOffres() throws Exception {
        // Given
        when(offreService.searchOffres(any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(
                new OffreResponse(1L, 2L, "Casque Audio", "Desc", "https://audio.com", Niche.TECH, Instant.now(), Set.of("audio"))
        )));

        // When / Then
        mockMvc.perform(get("/api/offres").param("niche", "TECH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Casque Audio"));
    }

    @Test
    @DisplayName("GET /api/offres/{id} -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenOffreDoesNotExist() throws Exception {
        // Given
        when(offreService.getOffreById(88888L)).thenThrow(new ResourceNotFoundException("Offre", 88888L));

        // When / Then
        mockMvc.perform(get("/api/offres/88888"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.instance").value("/api/offres/88888"));
    }

    @Test
    @DisplayName("POST /api/offres -> 409 Conflict si l'advertiser n'est pas actif")
    void shouldReturn409ProblemDetailWhenAdvertiserIsNotActive() throws Exception {
        // Given
        when(offreService.createOffre(any()))
                .thenThrow(new BusinessRuleViolationException("Seul un advertiser existant et actif peut créer une offre."));

        // When / Then
        mockMvc.perform(post("/api/offres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "advertiserId": 99999,
                                    "title": "Offre Inconnue",
                                    "description": "Desc",
                                    "landingUrl": "https://brand.com",
                                    "niche": "TECH",
                                    "tags": ["tech"]
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.instance").value("/api/offres"));
    }

    @Test
    @DisplayName("PUT /api/offres/{id} -> 200 OK lors de la mise à jour d'une offre")
    void shouldReturn200WhenOffreIsUpdated() throws Exception {
        // Given
        when(offreService.updateOffre(eq(5L), any())).thenReturn(new OffreResponse(
                5L, 2L, "Titre Modifié", "Nouvelle desc", "https://new.com",
                Niche.FOOD, Instant.now(), Set.of("bio")
        ));

        // When / Then
        mockMvc.perform(put("/api/offres/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "title": "Titre Modifié",
                                    "description": "Nouvelle desc",
                                    "landingUrl": "https://new.com",
                                    "niche": "FOOD",
                                    "tags": ["bio"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Titre Modifié"));
    }

    @Test
    @DisplayName("POST /api/offres/{id}/campaigns -> 201 Created lors de la création d'une campagne")
    void shouldReturn201WhenCampaignIsCreatedOnOffre() throws Exception {
        // Given
        when(campaignService.createCampaign(eq(5L), any())).thenReturn(new CampaignResponse(
                9L, 5L, "Noël", LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("100"), PayoutModel.CPC, new BigDecimal("0.5"), CampaignStatus.DRAFT
        ));

        // When / Then
        mockMvc.perform(post("/api/offres/5/campaigns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Noël",
                                    "startDate": "2026-11-10",
                                    "endDate": "2026-12-10",
                                    "budget": 100,
                                    "payoutModel": "CPC",
                                    "payoutValue": 0.5
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    @DisplayName("GET /api/offres/{id} -> 200 OK quand l'offre existe")
    void shouldReturnOffreDetailWhenFound() throws Exception {
        // Given
        when(offreService.getOffreById(5L)).thenReturn(new OffreDetailResponse(
                5L, 2L, "Montre", "Desc", "https://watch.com",
                Niche.TECH, Instant.now(), Set.of("tech"), List.of()
        ));

        // When / Then
        mockMvc.perform(get("/api/offres/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Montre"));
    }
}
