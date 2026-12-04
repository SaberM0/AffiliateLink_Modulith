package ma.youcode.affiliatelink.profile.controller;

import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.PasswordEncoderConfig;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.service.AdminProfileService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminProfileController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        PasswordEncoderConfig.class
})
class AdminProfileControllerIT {

    private static final CurrentUser ADMIN = new CurrentUser(100L, "admin@test.com", "pw", Role.ADMIN, true);
    private static final CurrentUser ADVERTISER = new CurrentUser(1L, "adv@test.com", "pw", Role.ADVERTISER, true);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminProfileService adminProfileService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("PATCH /api/admin/profiles/{id}/status sans token -> 401 ProblemDetail")
    void shouldReturn401WhenUnauthenticated() throws Exception {
        // When / Then
        mockMvc.perform(patch("/api/admin/profiles/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("PATCH /api/admin/profiles/{id}/status avec rôle ADVERTISER -> 403 ProblemDetail")
    void shouldReturn403WhenNotAdmin() throws Exception {
        // When / Then
        mockMvc.perform(patch("/api/admin/profiles/1/status")
                        .with(user(ADVERTISER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("PATCH statut par ADMIN -> 204 No Content")
    void shouldReturn204WhenStatusIsUpdatedByAdmin() throws Exception {
        // Given
        doNothing().when(adminProfileService).updateProfileStatus(eq(1L), any());

        // When / Then
        mockMvc.perform(patch("/api/admin/profiles/1/status")
                        .with(user(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("PATCH statut -> 400 Bad Request avec ProblemDetail")
    void shouldReturn400ProblemDetailWhenStatusIsInvalid() throws Exception {
        // When / Then
        mockMvc.perform(patch("/api/admin/profiles/1/status")
                        .with(user(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"STATUT_INEXISTANT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("PATCH statut -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenProfileDoesNotExist() throws Exception {
        // Given
        doThrow(new ResourceNotFoundException("Profil", 99999L))
                .when(adminProfileService).updateProfileStatus(eq(99999L), any());

        // When / Then
        mockMvc.perform(patch("/api/admin/profiles/99999/status")
                        .with(user(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("PATCH statut -> 409 Conflict avec ProblemDetail")
    void shouldReturn409ProblemDetailWhenTransitionIsIllegal() throws Exception {
        // Given
        doThrow(new IllegalStatusTransitionException("Transition de statut interdite"))
                .when(adminProfileService).updateProfileStatus(eq(1L), any());

        // When / Then
        mockMvc.perform(patch("/api/admin/profiles/1/status")
                        .with(user(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"SUSPENDED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").exists());
    }
}
