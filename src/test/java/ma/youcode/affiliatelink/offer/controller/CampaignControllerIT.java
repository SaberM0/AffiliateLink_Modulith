package ma.youcode.affiliatelink.offer.controller;

import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.offer.dto.response.CampaignResponse;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.service.CampaignService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CampaignController.class)
@Import(GlobalExceptionHandler.class)
class CampaignControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CampaignService campaignService;

    @Test
    @DisplayName("GET /api/campaigns -> 200 OK (liste, pas de 201 sur ce contrôleur)")
    void shouldReturnActiveCampaigns() throws Exception {
        when(campaignService.getActiveCampaigns()).thenReturn(List.of(new CampaignResponse(
                1L, 2L, "Active", LocalDate.now(), LocalDate.now().plusDays(5),
                new BigDecimal("300"), PayoutModel.CPC, new BigDecimal("0.20"), CampaignStatus.ACTIVE
        )));

        mockMvc.perform(get("/api/campaigns").param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    @DisplayName("PATCH statut -> 400 Bad Request avec ProblemDetail")
    void shouldReturn400ProblemDetailWhenStatusIsInvalid() throws Exception {
        mockMvc.perform(patch("/api/campaigns/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"UNKNOWN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("PATCH statut -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenCampaignDoesNotExist() throws Exception {
        doThrow(new ResourceNotFoundException("Campagne", 404L))
                .when(campaignService).updateCampaignStatus(eq(404L), any());

        mockMvc.perform(patch("/api/campaigns/404/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("PATCH statut -> 409 Conflict avec ProblemDetail")
    void shouldReturn409ProblemDetailWhenTransitionIsIllegal() throws Exception {
        doThrow(new IllegalStatusTransitionException("Transition interdite"))
                .when(campaignService).updateCampaignStatus(eq(1L), any());

        mockMvc.perform(patch("/api/campaigns/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ENDED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void shouldReturn204WhenStatusIsUpdated() throws Exception {
        doNothing().when(campaignService).updateCampaignStatus(eq(1L), any());

        mockMvc.perform(patch("/api/campaigns/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isNoContent());
    }
}
