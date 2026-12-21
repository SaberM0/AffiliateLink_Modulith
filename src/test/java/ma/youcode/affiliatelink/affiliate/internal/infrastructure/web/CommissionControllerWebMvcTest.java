package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.api.CommissionDecision;
import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import ma.youcode.affiliatelink.affiliate.internal.application.CommissionService;
import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.PasswordEncoderConfig;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CommissionController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        AffiliateExceptionHandler.class,
        PasswordEncoderConfig.class
})
class CommissionControllerWebMvcTest {

    private static final CurrentUser ADVERTISER_SALMA =
            new CurrentUser(10L, "salma@brand.com", "pw", Role.ADVERTISER, true);
    private static final CurrentUser PUBLISHER_AMINE =
            new CurrentUser(30L, "amine@test.com", "pw", Role.PUBLISHER, true);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CommissionService commissionService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("Scénario 5.1 : Salma valide une commission -> 200 VALIDEE")
    void shouldReturnValidatedCommission() throws Exception {
        Commission commission = commission(UUID.randomUUID());
        commission.validate(Instant.parse("2026-12-15T10:00:00Z"));
        when(commissionService.decide(10L, commission.getId(), CommissionDecision.VALIDER, null))
                .thenReturn(commission);

        mockMvc.perform(patch("/api/v1/commissions/{id}", commission.getId())
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commissionId").value(commission.getId().toString()))
                .andExpect(jsonPath("$.status").value("VALIDEE"));
    }

    @Test
    @DisplayName("Scénario 5.2 : Salma refuse une commission -> 200 REFUSEE avec motif")
    void shouldReturnRejectedCommission() throws Exception {
        Commission commission = commission(UUID.randomUUID());
        commission.reject("commande annulée", Instant.parse("2026-12-15T10:00:00Z"));
        when(commissionService.decide(10L, commission.getId(), CommissionDecision.REFUSER, "commande annulée"))
                .thenReturn(commission);

        mockMvc.perform(patch("/api/v1/commissions/{id}", commission.getId())
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.REFUSER, "commande annulée"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSEE"))
                .andExpect(jsonPath("$.motif").value("commande annulée"));
    }

    @Test
    @DisplayName("Scénario 5.2 : un publisher reçoit 403")
    void shouldRejectPublisherRole() throws Exception {
        UUID commissionId = UUID.randomUUID();

        mockMvc.perform(patch("/api/v1/commissions/{id}", commissionId)
                        .with(user(PUBLISHER_AMINE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Une requête non authentifiée reçoit 401")
    void shouldRejectUnauthenticated() throws Exception {
        mockMvc.perform(patch("/api/v1/commissions/{id}", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Une commission inconnue reçoit 404")
    void shouldReturn404ForUnknownCommission() throws Exception {
        UUID commissionId = UUID.randomUUID();
        when(commissionService.decide(10L, commissionId, CommissionDecision.VALIDER, null))
                .thenThrow(new ResourceNotFoundException("Commission introuvable"));

        mockMvc.perform(patch("/api/v1/commissions/{id}", commissionId)
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Une autre marque reçoit 403")
    void shouldReturn403ForAnotherAdvertiser() throws Exception {
        UUID commissionId = UUID.randomUUID();
        when(commissionService.decide(10L, commissionId, CommissionDecision.VALIDER, null))
                .thenThrow(new AccessDeniedException("La commission appartient à une autre marque."));

        mockMvc.perform(patch("/api/v1/commissions/{id}", commissionId)
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Une commission déjà refusée ou validée reçoit 409")
    void shouldReturn409ForFinalStatus() throws Exception {
        UUID commissionId = UUID.randomUUID();
        when(commissionService.decide(10L, commissionId, CommissionDecision.VALIDER, null))
                .thenThrow(new BusinessRuleViolationException(
                        "Une commission déjà validée ou refusée ne peut plus changer de statut."
                ));

        mockMvc.perform(patch("/api/v1/commissions/{id}", commissionId)
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Scénario 5.1 : tenter de modifier une commission VALIDEE reçoit 409")
    void shouldReturn409ForAlreadyValidatedCommission() throws Exception {
        UUID commissionId = UUID.randomUUID();
        when(commissionService.decide(10L, commissionId, CommissionDecision.VALIDER, null))
                .thenThrow(new BusinessRuleViolationException(
                        "Une commission déjà validée ou refusée ne peut plus changer de statut."
                ));

        mockMvc.perform(patch("/api/v1/commissions/{id}", commissionId)
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Un refus sans motif reçoit 409")
    void shouldReturn409WhenRefusalHasNoReason() throws Exception {
        UUID commissionId = UUID.randomUUID();
        when(commissionService.decide(10L, commissionId, CommissionDecision.REFUSER, null))
                .thenThrow(new BusinessRuleViolationException("Le motif du refus est obligatoire."));

        mockMvc.perform(patch("/api/v1/commissions/{id}", commissionId)
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.REFUSER, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le motif du refus est obligatoire."));
    }

    private static Commission commission(UUID commissionId) {
        Commission commission = new Commission(
                1L,
                UUID.randomUUID(),
                10L,
                30L,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("50.00"),
                Instant.parse("2026-12-15T09:00:00Z")
        );
        commission.setId(commissionId);
        return commission;
    }
}
