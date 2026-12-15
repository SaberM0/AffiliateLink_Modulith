package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.api.CommissionDecision;
import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CommissionControllerIT extends PostgresContainerSupport {

    private static final CurrentUser SALMA = new CurrentUser(10L, "salma@brand.ma", "pw", Role.ADVERTISER, true);
    private static final CurrentUser KARIM = new CurrentUser(20L, "karim@brand.ma", "pw", Role.ADVERTISER, true);
    private static final CurrentUser AMINE = new CurrentUser(30L, "amine@pub.ma", "pw", Role.PUBLISHER, true);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private ClickRepository clickRepository;

    @Autowired
    private CommissionRepository commissionRepository;

    @Autowired
    private CampaignBudgetRepository campaignBudgetRepository;

    @BeforeEach
    void clean() {
        commissionRepository.deleteAll();
        clickRepository.deleteAll();
        participationRepository.deleteAll();
        campaignBudgetRepository.deleteAll();
    }

    @Test
    @DisplayName("Scénario 5.1 : Salma valide une commission EN_ATTENTE")
    void shouldValidateCommission() throws Exception {
        Commission commission = createPendingCommission();

        mockMvc.perform(patch("/api/v1/commissions/{id}", commission.getId())
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALIDEE"));

        Commission persisted = commissionRepository.findById(commission.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(CommissionStatus.VALIDEE);
        assertThat(persisted.getDecidedAt()).isNotNull();
    }

    @Test
    @DisplayName("Scénario 5.2 : refus par Salma libère 50 MAD, puis toute nouvelle décision retourne 409")
    void shouldRejectCommissionAndPreventAnotherDecision() throws Exception {
        Commission commission = createPendingCommission();
        CampaignBudget budget = new CampaignBudget(1L, new BigDecimal("1000.00"), Instant.now());
        budget.reserve(new BigDecimal("100.00"), Instant.now());
        campaignBudgetRepository.save(budget);

        mockMvc.perform(patch("/api/v1/commissions/{id}", commission.getId())
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.REFUSER, "commande annulée"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSEE"))
                .andExpect(jsonPath("$.motif").value("commande annulée"));

        Commission persisted = commissionRepository.findById(commission.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(CommissionStatus.REFUSEE);
        assertThat(persisted.getRejectionReason()).isEqualTo("commande annulée");
        assertThat(campaignBudgetRepository.findById(1L).orElseThrow().getRemainingBudget())
                .isEqualByComparingTo("950.00");

        mockMvc.perform(patch("/api/v1/commissions/{id}", commission.getId())
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Scénario 5.2 : Amine et Karim ne peuvent pas décider de la commission")
    void shouldEnforceCommissionOwnershipAndRole() throws Exception {
        Commission commission = createPendingCommission();

        mockMvc.perform(patch("/api/v1/commissions/{id}", commission.getId())
                        .with(user(AMINE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/commissions/{id}", commission.getId())
                        .with(user(KARIM))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.REFUSER, "commande annulée"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Une commission inconnue reçoit 404")
    void shouldReturn404ForUnknownCommission() throws Exception {
        mockMvc.perform(patch("/api/v1/commissions/{id}", UUID.randomUUID())
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CommissionDecisionRequest(CommissionDecision.VALIDER, null))))
                .andExpect(status().isNotFound());
    }

    private Commission createPendingCommission() {
        Participation participation = participationRepository.save(
                new Participation(30L, 1L, "SALMA_COMMISSION_TEST")
        );
        UUID clickId = UUID.randomUUID();
        clickRepository.save(new Click(
                participation.getId(),
                1L,
                10L,
                "0".repeat(64),
                clickId,
                true,
                Instant.now()
        ));
        return commissionRepository.save(new Commission(
                1L,
                participation.getId(),
                10L,
                30L,
                clickId,
                null,
                new BigDecimal("50.00"),
                Instant.now()
        ));
    }
}
