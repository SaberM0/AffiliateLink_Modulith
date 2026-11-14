package ma.youcode.affiliatelink.profile.controller;

import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.service.AdminProfileService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminProfileController.class)
@Import(GlobalExceptionHandler.class)
class AdminProfileControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminProfileService adminProfileService;

    @Test
    @DisplayName("PATCH statut -> 204 No Content (pas de 201 sur ce contrôleur)")
    void shouldReturn204WhenStatusIsUpdated() throws Exception {
        doNothing().when(adminProfileService).updateProfileStatus(eq(1L), any());

        mockMvc.perform(patch("/api/admin/profiles/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("PATCH statut -> 400 Bad Request avec ProblemDetail")
    void shouldReturn400ProblemDetailWhenStatusIsInvalid() throws Exception {
        mockMvc.perform(patch("/api/admin/profiles/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"STATUT_INEXISTANT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("PATCH statut -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenProfileDoesNotExist() throws Exception {
        doThrow(new ResourceNotFoundException("Profil", 99999L))
                .when(adminProfileService).updateProfileStatus(eq(99999L), any());

        mockMvc.perform(patch("/api/admin/profiles/99999/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("PATCH statut -> 409 Conflict avec ProblemDetail")
    void shouldReturn409ProblemDetailWhenTransitionIsIllegal() throws Exception {
        doThrow(new IllegalStatusTransitionException("Transition de statut interdite"))
                .when(adminProfileService).updateProfileStatus(eq(1L), any());

        mockMvc.perform(patch("/api/admin/profiles/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"SUSPENDED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").exists());
    }
}
