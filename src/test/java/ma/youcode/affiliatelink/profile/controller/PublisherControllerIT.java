package ma.youcode.affiliatelink.profile.controller;

import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.PasswordEncoderConfig;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.dto.response.PublisherResponse;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.service.PublisherService;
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

@WebMvcTest(PublisherController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        PasswordEncoderConfig.class
})
class PublisherControllerIT {

    private static final CurrentUser ADMIN = new CurrentUser(100L, "admin@test.com", "pw", Role.ADMIN, true);
    private static final CurrentUser PUBLISHER_1 = new CurrentUser(1L, "pub1@test.com", "pw", Role.PUBLISHER, true);
    private static final CurrentUser ADVERTISER = new CurrentUser(2L, "adv@test.com", "pw", Role.ADVERTISER, true);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PublisherService publisherService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("GET /api/publishers sans token -> 401 ProblemDetail")
    void shouldReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/publishers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("GET /api/publishers réservé à ADMIN -> 403 pour PUBLISHER et ADVERTISER")
    void shouldReturn403WhenNotAdminOnList() throws Exception {
        mockMvc.perform(get("/api/publishers").with(user(PUBLISHER_1)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/publishers").with(user(ADVERTISER)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/publishers -> 200 OK pour ADMIN")
    void shouldReturnListForAdmin() throws Exception {
        // Given
        when(publisherService.getAllPublishers()).thenReturn(List.of(new PublisherResponse(
                1L, "pub1@test.com", ProfileStatus.ACTIVE, Instant.now(),
                "Sarah", "Connor", Niche.TECH, "Bio", "France"
        )));

        // When / Then
        mockMvc.perform(get("/api/publishers").with(user(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].firstName").value("Sarah"));
    }

    @Test
    @DisplayName("GET /api/publishers/{id} -> 200 pour le propriétaire, 403 pour un autre publisher")
    void shouldEnforceOwnershipOnGetById() throws Exception {
        // Given
        when(publisherService.getPublisherById(1L)).thenReturn(new PublisherResponse(
                1L, "pub1@test.com", ProfileStatus.ACTIVE, Instant.now(),
                "Sarah", "Connor", Niche.TECH, "Bio", "France"
        ));

        // When / Then
        mockMvc.perform(get("/api/publishers/1").with(user(PUBLISHER_1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));

        mockMvc.perform(get("/api/publishers/99").with(user(PUBLISHER_1)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("GET /api/publishers/{id} par ADMIN -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenPublisherDoesNotExist() throws Exception {
        // Given
        when(publisherService.getPublisherById(99999L))
                .thenThrow(new ResourceNotFoundException("Publisher", 99999L));

        // When / Then
        mockMvc.perform(get("/api/publishers/99999").with(user(ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").exists());
    }
}
