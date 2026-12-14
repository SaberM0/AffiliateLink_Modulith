package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import ma.youcode.affiliatelink.affiliate.api.ParticipationResponse;
import ma.youcode.affiliatelink.affiliate.internal.application.ParticipationException;
import ma.youcode.affiliatelink.affiliate.internal.application.ParticipationService;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.PasswordEncoderConfig;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ParticipationController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        AffiliateExceptionHandler.class,
        PasswordEncoderConfig.class
})
class ParticipationControllerWebMvcTest {

    private static final CurrentUser PUBLISHER_AMINE =
            new CurrentUser(10L, "amine@test.com", "pw", Role.PUBLISHER, true);
    private static final CurrentUser ADVERTISER_SALMA =
            new CurrentUser(20L, "salma@brand.com", "pw", Role.ADVERTISER, true);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ParticipationService participationService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("Scénario 1.1 : Amine rejoint une campagne active -> 201 avec lien d'affiliation")
    void shouldCreateParticipationForActivePublisher() throws Exception {
        UUID participationId = UUID.randomUUID();
        when(participationService.join(1L, 10L))
                .thenReturn(new ParticipationResponse(participationId, "AbCdEfGh12345678", "/r/AbCdEfGh12345678"));

        mockMvc.perform(post("/api/v1/campaigns/1/participations")
                        .with(user(PUBLISHER_AMINE)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.participationId").value(participationId.toString()))
                .andExpect(jsonPath("$.affiliateCode").value("AbCdEfGh12345678"))
                .andExpect(jsonPath("$.affiliateUrl").value("/r/AbCdEfGh12345678"));
    }

    @Test
    @DisplayName("Scénario 1.2 : requête anonyme -> 401 ProblemDetail")
    void shouldRejectUnauthenticatedUser() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/1/participations"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("Scénario 1.2 : Salma (ADVERTISER) tente de rejoindre -> 403 ProblemDetail")
    void shouldRejectNonPublisherRole() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/1/participations")
                        .with(user(ADVERTISER_SALMA)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Scénario 1.2 : Nora (PENDING) tente de rejoindre -> 409 PUBLISHER_NOT_ACTIVE")
    void shouldReturnConflictWhenPublisherInactive() throws Exception {
        when(participationService.join(1L, 10L))
                .thenThrow(new ParticipationException(HttpStatus.CONFLICT, "PUBLISHER_NOT_ACTIVE",
                        "Le publisher n'existe pas ou n'est pas actif."));

        mockMvc.perform(post("/api/v1/campaigns/1/participations")
                        .with(user(PUBLISHER_AMINE)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PUBLISHER_NOT_ACTIVE"));
    }

    @Test
    @DisplayName("Scénario 1.2 : participation en double -> 409 ALREADY_PARTICIPATING")
    void shouldReturnConflictWhenAlreadyParticipating() throws Exception {
        when(participationService.join(1L, 10L))
                .thenThrow(new ParticipationException(HttpStatus.CONFLICT, "ALREADY_PARTICIPATING",
                        "Le publisher participe déjà à cette campagne."));

        mockMvc.perform(post("/api/v1/campaigns/1/participations")
                        .with(user(PUBLISHER_AMINE)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_PARTICIPATING"));
    }
}
