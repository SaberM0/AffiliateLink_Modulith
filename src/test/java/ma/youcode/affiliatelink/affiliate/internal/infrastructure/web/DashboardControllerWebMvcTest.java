package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import ma.youcode.affiliatelink.affiliate.internal.application.DashboardService;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        PasswordEncoderConfig.class
})
class DashboardControllerWebMvcTest {

    private static final CurrentUser PUBLISHER_AMINE =
            new CurrentUser(10L, "amine@test.com", "pw", Role.PUBLISHER, true);
    private static final CurrentUser ADVERTISER_SALMA =
            new CurrentUser(20L, "salma@brand.com", "pw", Role.ADVERTISER, true);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DashboardService dashboardService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("Le dashboard Publisher est paginé et filtré par le principal")
    void shouldReturnPublisherDashboardForAuthenticatedPublisher() throws Exception {
        UUID participationId = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(1, 5, Sort.by("id").ascending());
        when(dashboardService.getPublisherParticipations(eq(10L), any()))
                .thenReturn(new PageImpl<>(List.of(new DashboardService.PublisherParticipation(
                        participationId, 1L, 3L, 1L, 2L,
                        List.of(new DashboardService.CommissionStatusTotal(
                                CommissionStatus.VALIDEE, 1L, new BigDecimal("50.00")
                        )),
                        List.of()
                )), pageable, 6));

        mockMvc.perform(get("/api/v1/dashboard/participations?page=1&size=5")
                        .with(user(PUBLISHER_AMINE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.content[0].participationId").value(participationId.toString()))
                .andExpect(jsonPath("$.content[0].billableClicks").value(3))
                .andExpect(jsonPath("$.content[0].commissionsByStatus[0].amount").value(50.00));

        verify(dashboardService).getPublisherParticipations(
                eq(10L), eq(PageRequest.of(1, 5, Sort.by("id").ascending()))
        );
    }

    @Test
    @DisplayName("Le dashboard Advertiser utilise l'identité authentifiée et retourne des campagnes paginées")
    void shouldReturnAdvertiserDashboardForAuthenticatedAdvertiser() throws Exception {
        PageRequest pageable = PageRequest.of(0, 10, Sort.by("id").ascending());
        when(dashboardService.getAdvertiserCampaigns(eq(20L), any()))
                .thenReturn(new PageImpl<>(List.of(new DashboardService.AdvertiserCampaign(
                        1L, 3L, 1L, 2L,
                        List.of(new DashboardService.CommissionStatusTotal(
                                CommissionStatus.VALIDEE, 1L, new BigDecimal("50.00")
                        )),
                        new BigDecimal("1000.00"), new BigDecimal("50.00"), List.of()
                )), pageable, 1));

        mockMvc.perform(get("/api/v1/dashboard/campaigns")
                        .with(user(ADVERTISER_SALMA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].campaignId").value(1))
                .andExpect(jsonPath("$.content[0].totalBudget").value(1000.00))
                .andExpect(jsonPath("$.content[0].committedBudget").value(50.00));

        verify(dashboardService).getAdvertiserCampaigns(
                eq(20L), eq(PageRequest.of(0, 10, Sort.by("id").ascending()))
        );
    }

    @Test
    @DisplayName("L'accès aux statistiques d'une campagne étrangère retourne 403")
    void shouldRejectAccessToAnotherAdvertisersCampaign() throws Exception {
        when(dashboardService.getAdvertiserCampaign(20L, 99L))
                .thenThrow(new AccessDeniedException("La campagne appartient à un autre annonceur."));

        mockMvc.perform(get("/api/v1/dashboard/campaigns/99")
                        .with(user(ADVERTISER_SALMA)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Un publisher ne peut pas consulter le dashboard Advertiser")
    void shouldRejectPublisherOnAdvertiserDashboard() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/campaigns")
                        .with(user(PUBLISHER_AMINE)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Un advertiser ne peut pas consulter le dashboard Publisher")
    void shouldRejectAdvertiserOnPublisherDashboard() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/participations")
                        .with(user(ADVERTISER_SALMA)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Une requête anonyme ne peut pas consulter le dashboard Publisher")
    void shouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/participations"))
                .andExpect(status().isUnauthorized());
    }
}
