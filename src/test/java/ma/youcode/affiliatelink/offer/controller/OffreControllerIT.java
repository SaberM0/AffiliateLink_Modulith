package ma.youcode.affiliatelink.offer.controller;

import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.PasswordEncoderConfig;
import ma.youcode.affiliatelink.common.Role;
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
import ma.youcode.affiliatelink.security.config.SecurityConfig;
import ma.youcode.affiliatelink.security.filter.JwtAuthenticationFilter;
import ma.youcode.affiliatelink.security.handler.ProblemDetailAccessDeniedHandler;
import ma.youcode.affiliatelink.security.handler.ProblemDetailAuthenticationEntryPoint;
import ma.youcode.affiliatelink.security.service.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OffreController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        PasswordEncoderConfig.class
})
class OffreControllerIT {

    private static final CurrentUser ADVERTISER = new CurrentUser(2L, "adv@brand.com", "pw", Role.ADVERTISER, true);
    private static final CurrentUser PUBLISHER = new CurrentUser(3L, "pub@test.com", "pw", Role.PUBLISHER, true);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OffreService offreService;

    @MockitoBean
    private CampaignService campaignService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("GET /api/offres sans token -> 401 ProblemDetail")
    void shouldReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/offres"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("POST /api/offres par PUBLISHER -> 403 ProblemDetail")
    void shouldReturn403WhenPublisherTriesToCreateOffre() throws Exception {
        mockMvc.perform(post("/api/offres")
                        .with(user(PUBLISHER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "advertiserId": 2,
                                    "title": "Offre Interdite",
                                    "landingUrl": "https://brand.com",
                                    "niche": "TECH"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    @Test
    @DisplayName("POST /api/offres -> 201 Created pour ADVERTISER")
    void shouldReturn201WhenOffreIsCreated() throws Exception {
        // Given
        when(offreService.createOffre(any(), eq(2L))).thenReturn(new OffreResponse(
                1L, 2L, "Smartphone Flagship", "Desc", "https://brand.com",
                Niche.TECH, Instant.now(), Set.of("ia", "tech")
        ));

        // When / Then
        mockMvc.perform(post("/api/offres")
                        .with(user(ADVERTISER))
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
    @DisplayName("POST /api/offres -> 403 si le service rejette une usurpation d'advertiserId")
    void shouldReturn403WhenServiceRejectsOwnership() throws Exception {
        // Given
        when(offreService.createOffre(any(), eq(2L)))
                .thenThrow(new AccessDeniedException("Vous ne pouvez créer une offre que pour votre propre compte."));

        // When / Then
        mockMvc.perform(post("/api/offres")
                        .with(user(ADVERTISER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "advertiserId": 99,
                                    "title": "Offre Usurpée",
                                    "landingUrl": "https://brand.com",
                                    "niche": "TECH"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("POST /api/offres -> 400 Bad Request avec ProblemDetail complet")
    void shouldReturn400ProblemDetailWhenPayloadIsInvalid() throws Exception {
        mockMvc.perform(post("/api/offres")
                        .with(user(ADVERTISER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "advertiserId": 2,
                                    "title": "",
                                    "landingUrl": "",
                                    "niche": "TECH"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @DisplayName("GET /api/offres?niche=INVALIDE -> 400 Bad Request avec ProblemDetail")
    void shouldReturn400ProblemDetailWhenQueryParamIsInvalid() throws Exception {
        mockMvc.perform(get("/api/offres").with(user(PUBLISHER)).param("niche", "INEXISTANTE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("GET /api/offres -> 200 OK pour PUBLISHER authentifié")
    void shouldReturn200WhenSearchingOffresAsPublisher() throws Exception {
        when(offreService.searchOffres(any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(
                new OffreResponse(1L, 2L, "Casque Audio", "Desc", "https://audio.com", Niche.TECH, Instant.now(), Set.of("audio"))
        )));

        mockMvc.perform(get("/api/offres").with(user(PUBLISHER)).param("niche", "TECH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Casque Audio"));
    }

    @Test
    @DisplayName("GET /api/offres/{id} -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenOffreDoesNotExist() throws Exception {
        when(offreService.getOffreById(88888L)).thenThrow(new ResourceNotFoundException("Offre", 88888L));

        mockMvc.perform(get("/api/offres/88888").with(user(PUBLISHER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("POST /api/offres -> 409 Conflict si l'advertiser n'est pas actif")
    void shouldReturn409ProblemDetailWhenAdvertiserIsNotActive() throws Exception {
        when(offreService.createOffre(any(), eq(2L)))
                .thenThrow(new BusinessRuleViolationException("Seul un advertiser existant et actif peut créer une offre."));

        mockMvc.perform(post("/api/offres")
                        .with(user(ADVERTISER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "advertiserId": 2,
                                    "title": "Offre Invalide",
                                    "description": "Desc",
                                    "landingUrl": "https://brand.com",
                                    "niche": "TECH",
                                    "tags": ["tech"]
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @DisplayName("PUT /api/offres/{id} -> 200 OK lors de la mise à jour d'une offre")
    void shouldReturn200WhenOffreIsUpdated() throws Exception {
        when(offreService.updateOffre(eq(5L), any(), eq(2L))).thenReturn(new OffreResponse(
                5L, 2L, "Titre Modifié", "Nouvelle desc", "https://new.com",
                Niche.FOOD, Instant.now(), Set.of("bio")
        ));

        mockMvc.perform(put("/api/offres/5")
                        .with(user(ADVERTISER))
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
    @DisplayName("POST /api/offres/{id}/campaigns -> 201 Created")
    void shouldReturn201WhenCampaignIsCreatedOnOffre() throws Exception {
        when(campaignService.createCampaign(eq(5L), any(), eq(2L))).thenReturn(new CampaignResponse(
                9L, 5L, "Noël", LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("100"), PayoutModel.CPC, new BigDecimal("0.5"), CampaignStatus.DRAFT
        ));

        mockMvc.perform(post("/api/offres/5/campaigns")
                        .with(user(ADVERTISER))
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
    @DisplayName("GET /api/offres/{id} -> 200 OK")
    void shouldReturnOffreDetailWhenFound() throws Exception {
        when(offreService.getOffreById(5L)).thenReturn(new OffreDetailResponse(
                5L, 2L, "Montre", "Desc", "https://watch.com",
                Niche.TECH, Instant.now(), Set.of("tech"), List.of(new CampaignResponse(
                        9L, 5L, "Campagne archivée", LocalDate.now(), LocalDate.now().plusDays(10),
                        new BigDecimal("100"), PayoutModel.CPC, new BigDecimal("0.5"), CampaignStatus.ARCHIVED
                ))
        ));

        mockMvc.perform(get("/api/offres/5").with(user(PUBLISHER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Montre"))
                .andExpect(jsonPath("$.campaigns[0].status").value("ARCHIVED"));
    }
}
