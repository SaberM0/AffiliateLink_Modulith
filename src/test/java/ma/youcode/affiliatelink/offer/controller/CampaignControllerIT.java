package ma.youcode.affiliatelink.offer.controller;

import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.PasswordEncoderConfig;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.offer.dto.response.CampaignResponse;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.service.CampaignService;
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
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CampaignController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        PasswordEncoderConfig.class
})
class CampaignControllerIT {

    private static final CurrentUser ADVERTISER = new CurrentUser(2L, "adv@brand.com", "pw", Role.ADVERTISER, true);
    private static final CurrentUser PUBLISHER = new CurrentUser(3L, "pub@test.com", "pw", Role.PUBLISHER, true);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CampaignService campaignService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("GET /api/campaigns sans token -> 401 ProblemDetail")
    void shouldReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/campaigns"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("GET /api/campaigns -> 200 OK pour PUBLISHER authentifié")
    void shouldReturnActiveCampaigns() throws Exception {
        // Given
        when(campaignService.getActiveCampaigns()).thenReturn(List.of(new CampaignResponse(
                1L, 2L, "Active", LocalDate.now(), LocalDate.now().plusDays(5),
                new BigDecimal("300"), PayoutModel.CPC, new BigDecimal("0.20"), CampaignStatus.ACTIVE
        )));

        // When / Then
        mockMvc.perform(get("/api/campaigns").with(user(PUBLISHER)).param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    @DisplayName("GET /api/campaigns sérialise ARCHIVED dans la réponse")
    void shouldSerializeArchivedCampaignStatus() throws Exception {
        when(campaignService.getActiveCampaigns()).thenReturn(List.of(new CampaignResponse(
                1L, 2L, "Archived", LocalDate.now(), LocalDate.now().plusDays(5),
                new BigDecimal("300"), PayoutModel.CPC, new BigDecimal("0.20"), CampaignStatus.ARCHIVED
        )));

        mockMvc.perform(get("/api/campaigns").with(user(PUBLISHER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("ARCHIVED"));
    }

    @Test
    @DisplayName("PATCH /api/campaigns/{id}/status par PUBLISHER -> 403 ProblemDetail")
    void shouldReturn403WhenPublisherUpdatesCampaignStatus() throws Exception {
        mockMvc.perform(patch("/api/campaigns/1/status")
                        .with(user(PUBLISHER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("PATCH statut -> 400 Bad Request avec ProblemDetail")
    void shouldReturn400ProblemDetailWhenStatusIsInvalid() throws Exception {
        mockMvc.perform(patch("/api/campaigns/1/status")
                        .with(user(ADVERTISER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"UNKNOWN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"));
    }

    @Test
    @DisplayName("PATCH statut -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenCampaignDoesNotExist() throws Exception {
        // Given
        doThrow(new ResourceNotFoundException("Campagne", 404L))
                .when(campaignService).updateCampaignStatus(eq(404L), any(), eq(2L));

        // When / Then
        mockMvc.perform(patch("/api/campaigns/404/status")
                        .with(user(ADVERTISER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("PATCH statut -> 409 Conflict avec ProblemDetail")
    void shouldReturn409ProblemDetailWhenTransitionIsIllegal() throws Exception {
        // Given
        doThrow(new IllegalStatusTransitionException("Transition interdite"))
                .when(campaignService).updateCampaignStatus(eq(1L), any(), eq(2L));

        // When / Then
        mockMvc.perform(patch("/api/campaigns/1/status")
                        .with(user(ADVERTISER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ENDED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @DisplayName("PATCH statut -> 204 No Content pour ADVERTISER")
    void shouldReturn204WhenStatusIsUpdated() throws Exception {
        // Given
        doNothing().when(campaignService).updateCampaignStatus(eq(1L), any(), eq(2L));

        // When / Then
        mockMvc.perform(patch("/api/campaigns/1/status")
                        .with(user(ADVERTISER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("PATCH statut accepte ARCHIVED")
    void shouldAcceptArchivedStatus() throws Exception {
        doNothing().when(campaignService).updateCampaignStatus(eq(1L), any(), eq(2L));

        mockMvc.perform(patch("/api/campaigns/1/status")
                        .with(user(ADVERTISER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ARCHIVED\"}"))
                .andExpect(status().isNoContent());

        verify(campaignService).updateCampaignStatus(
                eq(1L), argThat(request -> request.status() == CampaignStatus.ARCHIVED), eq(2L)
        );
    }
}
