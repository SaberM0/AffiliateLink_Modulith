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
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OffreController.class)
@Import(GlobalExceptionHandler.class)
class OffreControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OffreService offreService;

    @MockitoBean
    private CampaignService campaignService;

    @Test
    @DisplayName("POST /api/offres -> 201 Created")
    void shouldReturn201WhenOffreIsCreated() throws Exception {
        when(offreService.createOffre(any())).thenReturn(new OffreResponse(
                1L, 2L, "Smartphone Flagship", "Desc", "https://brand.com",
                Niche.TECH, Instant.now(), Set.of("ia", "tech")
        ));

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
    @DisplayName("POST /api/offres -> 400 Bad Request avec ProblemDetail")
    void shouldReturn400ProblemDetailWhenPayloadIsInvalid() throws Exception {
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
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("GET /api/offres/{id} -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenOffreDoesNotExist() throws Exception {
        when(offreService.getOffreById(88888L)).thenThrow(new ResourceNotFoundException("Offre", 88888L));

        mockMvc.perform(get("/api/offres/88888"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("POST /api/offres -> 409 Conflict si l'advertiser n'est pas actif")
    void shouldReturn409ProblemDetailWhenAdvertiserIsNotActive() throws Exception {
        when(offreService.createOffre(any()))
                .thenThrow(new BusinessRuleViolationException("Seul un advertiser existant et actif peut créer une offre."));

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
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void shouldReturn201WhenCampaignIsCreatedOnOffre() throws Exception {
        when(campaignService.createCampaign(eq(5L), any())).thenReturn(new CampaignResponse(
                9L, 5L, "Noël", LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("100"), PayoutModel.CPC, new BigDecimal("0.5"), CampaignStatus.DRAFT
        ));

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
    void shouldReturnOffreDetailWhenFound() throws Exception {
        when(offreService.getOffreById(5L)).thenReturn(new OffreDetailResponse(
                5L, 2L, "Montre", "Desc", "https://watch.com",
                Niche.TECH, Instant.now(), Set.of("tech"), List.of()
        ));

        mockMvc.perform(get("/api/offres/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Montre"));
    }
}
