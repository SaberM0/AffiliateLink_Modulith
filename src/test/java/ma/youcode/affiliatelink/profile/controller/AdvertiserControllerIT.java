package ma.youcode.affiliatelink.profile.controller;

import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.PasswordEncoderConfig;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.dto.response.AdvertiserResponse;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.service.AdvertiserService;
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
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdvertiserController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        PasswordEncoderConfig.class
})
class AdvertiserControllerIT {

    private static final CurrentUser ADMIN = new CurrentUser(100L, "admin@test.com", "pw", Role.ADMIN, true);
    private static final CurrentUser ADVERTISER_1 = new CurrentUser(1L, "adv1@test.com", "pw", Role.ADVERTISER, true);
    private static final CurrentUser PUBLISHER = new CurrentUser(2L, "pub@test.com", "pw", Role.PUBLISHER, true);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdvertiserService advertiserService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("GET /api/advertisers sans authentification -> 401 ProblemDetail")
    void shouldReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/advertisers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("GET /api/advertisers réservé à ADMIN -> 403 pour ADVERTISER et PUBLISHER")
    void shouldReturn403WhenNotAdminOnList() throws Exception {
        mockMvc.perform(get("/api/advertisers").with(user(ADVERTISER_1)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/advertisers").with(user(PUBLISHER)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/advertisers -> 200 OK pour ADMIN")
    void shouldReturnListForAdmin() throws Exception {
        // Given
        when(advertiserService.getAllAdvertisers()).thenReturn(List.of(new AdvertiserResponse(
                1L, "marketing@techcorp.io", ProfileStatus.ACTIVE, Instant.now(),
                "TechCorp", "Cloud", "https://techcorp.io"
        )));

        // When / Then
        mockMvc.perform(get("/api/advertisers").with(user(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].companyName").value("TechCorp"));
    }

    @Test
    @DisplayName("GET /api/advertisers/{id} -> 200 pour le propriétaire, 403 pour un autre advertiser")
    void shouldEnforceOwnershipOnGetById() throws Exception {
        // Given
        when(advertiserService.getAdvertiserById(1L)).thenReturn(new AdvertiserResponse(
                1L, "adv1@test.com", ProfileStatus.ACTIVE, Instant.now(), "Brand 1", "Tech", "https://b1.com"
        ));

        // When / Then
        mockMvc.perform(get("/api/advertisers/1").with(user(ADVERTISER_1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));

        mockMvc.perform(get("/api/advertisers/99").with(user(ADVERTISER_1)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("GET /api/advertisers/{id} par ADMIN -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenAdvertiserDoesNotExist() throws Exception {
        // Given
        when(advertiserService.getAdvertiserById(88888L))
                .thenThrow(new ResourceNotFoundException("Advertiser", 88888L));

        // When / Then
        mockMvc.perform(get("/api/advertisers/88888").with(user(ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").exists())
                .andExpect(jsonPath("$.detail").exists());
    }
}
