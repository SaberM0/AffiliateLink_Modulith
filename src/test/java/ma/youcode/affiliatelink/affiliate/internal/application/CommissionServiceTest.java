package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import ma.youcode.affiliatelink.affiliate.api.CommissionDecision;
import ma.youcode.affiliatelink.affiliate.api.ConversionType;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import ma.youcode.affiliatelink.affiliate.internal.domain.Conversion;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommissionServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-15T09:00:00Z");

    @Mock
    private CommissionRepository commissionRepository;

    @Mock
    private BudgetService budgetService;

    private CommissionService commissionService;

    @BeforeEach
    void setUp() {
        commissionService = new CommissionService(
                commissionRepository, budgetService, Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    @DisplayName("Calcule correctement les commissions CPA_FIXED, CPL et CPA_PERCENT")
    void shouldCalculateCommissionAmountsByPayoutModel() {
        CampaignDto cpaFixed = campaign(PayoutModel.CPA_FIXED, "50.00");
        CampaignDto cpl = campaign(PayoutModel.CPL, "15.00");
        CampaignDto cpaPercent = campaign(PayoutModel.CPA_PERCENT, "10.00");

        assertThat(commissionService.calculateAmount(cpaFixed, null)).isEqualByComparingTo("50.00");
        assertThat(commissionService.calculateAmount(cpl, null)).isEqualByComparingTo("15.00");
        assertThat(commissionService.calculateAmount(cpaPercent, new BigDecimal("250.00"))).isEqualByComparingTo("25.00");
    }

    @Test
    @DisplayName("Scénario 4.1 : crée une commission EN_ATTENTE liée à la conversion")
    void shouldCreatePendingCommissionForConversion() {
        UUID conversionId = UUID.randomUUID();
        Conversion conversion = new Conversion(
                UUID.randomUUID(), UUID.randomUUID(), 1L, 10L, 30L,
                "CMD-1001", ConversionType.SALE, null, FIXED_NOW
        );
        conversion.setId(conversionId);
        when(commissionRepository.save(any(Commission.class))).thenAnswer(inv -> {
            Commission c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        Commission saved = commissionService.createCommissionForConversion(conversion, new BigDecimal("50.00"));

        assertThat(saved.getStatus()).isEqualTo(CommissionStatus.EN_ATTENTE);
        assertThat(saved.getAmount()).isEqualByComparingTo("50.00");
        assertThat(saved.getConversionId()).isEqualTo(conversionId);
        assertThat(saved.getPublisherId()).isEqualTo(30L);
    }

    @Test
    @DisplayName("Scénario 4.2 : clic CPC facturable avec budget suffisant crée une commission EN_ATTENTE")
    void shouldCreatePendingCommissionForBillableCpcClick() {
        CampaignDto cpc = campaign(PayoutModel.CPC, "400.00");
        Click billableClick = new Click(UUID.randomUUID(), 1L, 10L, "0".repeat(64), UUID.randomUUID(), true, FIXED_NOW);
        when(commissionRepository.save(any(Commission.class))).thenAnswer(inv -> inv.getArgument(0));

        Optional<Commission> created = commissionService.createForBillableClick(billableClick, 30L, cpc);

        assertThat(created).isPresent();
        assertThat(created.get().getStatus()).isEqualTo(CommissionStatus.EN_ATTENTE);
        assertThat(created.get().getAmount()).isEqualByComparingTo("400.00");
        assertThat(created.get().getConversionId()).isNull();
        verify(budgetService, never()).tryReserveForClick(any(), any());
    }

    @Test
    @DisplayName("La réservation CPC est séparée de la création de commission")
    void shouldReserveBudgetBeforeCreatingCommission() {
        CampaignDto cpc = campaign(PayoutModel.CPC, "400.00");
        Click nonBillable = new Click(UUID.randomUUID(), 1L, 10L, "0".repeat(64), UUID.randomUUID(), false, FIXED_NOW);
        Click billable = new Click(UUID.randomUUID(), 1L, 10L, "0".repeat(64), UUID.randomUUID(), true, FIXED_NOW);
        when(budgetService.tryReserveForClick(cpc, new BigDecimal("400.00"))).thenReturn(false);
        when(commissionRepository.save(any(Commission.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(commissionService.createForBillableClick(nonBillable, 30L, cpc)).isEmpty();
        assertThat(commissionService.tryReserveForBillableClick(cpc)).isFalse();
        assertThat(commissionService.createForBillableClick(billable, 30L, cpc)).isPresent();
        verify(commissionRepository).save(any(Commission.class));
    }

    @Test
    @DisplayName("La réservation CPC réussie délègue au service de budget")
    void shouldDelegateBillableClickReservation() {
        CampaignDto cpc = campaign(PayoutModel.CPC, "400.00");
        when(budgetService.tryReserveForClick(cpc, new BigDecimal("400.00"))).thenReturn(true);

        assertThat(commissionService.tryReserveForBillableClick(cpc)).isTrue();

        verify(budgetService).tryReserveForClick(cpc, new BigDecimal("400.00"));
    }

    @Test
    @DisplayName("Un modèle non-CPC ne tente pas de réserver un budget CPC")
    void shouldNotReserveBudgetForNonCpcCampaign() {
        CampaignDto cpa = campaign(PayoutModel.CPA_FIXED, "50.00");

        assertThat(commissionService.tryReserveForBillableClick(cpa)).isFalse();

        verify(commissionRepository, never()).save(any());
        verify(budgetService, never()).tryReserveForClick(any(), any());
    }

    @Test
    @DisplayName("Scénario 5.1 : l'advertiser de la campagne valide une commission EN_ATTENTE")
    void shouldValidatePendingCommission() {
        Commission commission = pendingCommission();
        when(commissionRepository.findByIdForUpdate(commission.getId())).thenReturn(Optional.of(commission));
        when(commissionRepository.save(commission)).thenReturn(commission);

        Commission decided = commissionService.decide(
                10L, commission.getId(), CommissionDecision.VALIDER, null
        );

        assertThat(decided.getStatus()).isEqualTo(CommissionStatus.VALIDEE);
        assertThat(decided.getDecidedAt()).isEqualTo(FIXED_NOW);
        assertThat(decided.getRejectionReason()).isNull();
        verify(budgetService, never()).release(any(), any());
    }

    @Test
    @DisplayName("Scénario 5.2 : l'advertiser refuse une commission avec motif et libère 50 MAD")
    void shouldRejectPendingCommissionAndReleaseBudget() {
        Commission commission = pendingCommission();
        when(commissionRepository.findByIdForUpdate(commission.getId())).thenReturn(Optional.of(commission));
        when(commissionRepository.save(commission)).thenReturn(commission);

        Commission decided = commissionService.decide(
                10L, commission.getId(), CommissionDecision.REFUSER, "commande annulée"
        );

        assertThat(decided.getStatus()).isEqualTo(CommissionStatus.REFUSEE);
        assertThat(decided.getRejectionReason()).isEqualTo("commande annulée");
        assertThat(decided.getDecidedAt()).isEqualTo(FIXED_NOW);
        verify(budgetService).release(1L, new BigDecimal("50.00"));
    }

    @Test
    @DisplayName("Scénario 5.2 : un publisher ne peut pas décider d'une commission")
    void shouldRejectDecisionFromAnotherRole() {
        Commission commission = pendingCommission();
        when(commissionRepository.findByIdForUpdate(commission.getId())).thenReturn(Optional.of(commission));

        assertThatThrownBy(() -> commissionService.decide(
                30L, commission.getId(), CommissionDecision.VALIDER, null
        ))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Scénario 5.2 : une autre marque ne peut pas décider de la commission")
    void shouldRejectDecisionFromAnotherAdvertiser() {
        Commission commission = pendingCommission();
        when(commissionRepository.findByIdForUpdate(commission.getId())).thenReturn(Optional.of(commission));

        assertThatThrownBy(() -> commissionService.decide(
                99L, commission.getId(), CommissionDecision.REFUSER, "autre marque"
        ))
                .isInstanceOf(AccessDeniedException.class);
        verify(budgetService, never()).release(any(), any());
    }

    @Test
    @DisplayName("Scénario 5.2 : une commission refusée ne peut plus changer de statut")
    void shouldRejectDecisionForAlreadyRefusedCommission() {
        Commission commission = pendingCommission();
        commission.reject("commande annulée", FIXED_NOW);
        when(commissionRepository.findByIdForUpdate(commission.getId())).thenReturn(Optional.of(commission));

        assertThatThrownBy(() -> commissionService.decide(
                10L, commission.getId(), CommissionDecision.VALIDER, null
        ))
                .isInstanceOf(BusinessRuleViolationException.class);
        verify(commissionRepository, never()).save(any());
        verify(budgetService, never()).release(any(), any());
    }

    @Test
    @DisplayName("Scénario 5.1 : une commission validée ne peut plus changer de statut")
    void shouldRejectDecisionForAlreadyValidatedCommission() {
        Commission commission = pendingCommission();
        commission.validate(FIXED_NOW);
        when(commissionRepository.findByIdForUpdate(commission.getId())).thenReturn(Optional.of(commission));

        assertThatThrownBy(() -> commissionService.decide(
                10L, commission.getId(), CommissionDecision.REFUSER, "commande annulée"
        ))
                .isInstanceOf(BusinessRuleViolationException.class);
        verify(commissionRepository, never()).save(any());
        verify(budgetService, never()).release(any(), any());
    }

    @Test
    @DisplayName("Refuser une commission sans motif est une violation de règle métier")
    void shouldRejectRefusalWithoutReason() {
        Commission commission = pendingCommission();
        when(commissionRepository.findByIdForUpdate(commission.getId())).thenReturn(Optional.of(commission));

        assertThatThrownBy(() -> commissionService.decide(
                10L, commission.getId(), CommissionDecision.REFUSER, " "
        ))
                .isInstanceOf(BusinessRuleViolationException.class);
        verify(commissionRepository, never()).save(any());
        verify(budgetService, never()).release(any(), any());
    }

    @Test
    @DisplayName("Une commission inconnue retourne une ressource introuvable")
    void shouldRejectUnknownCommission() {
        UUID commissionId = UUID.randomUUID();
        when(commissionRepository.findByIdForUpdate(commissionId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commissionService.decide(
                10L, commissionId, CommissionDecision.VALIDER, null
        ))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private static Commission pendingCommission() {
        Commission commission = new Commission(
                1L,
                UUID.randomUUID(),
                10L,
                30L,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("50.00"),
                FIXED_NOW
        );
        commission.setId(UUID.randomUUID());
        return commission;
    }

    private static CampaignDto campaign(PayoutModel model, String payoutValue) {
        return new CampaignDto(
                1L, 1L, "Campagne", null, null,
                new BigDecimal("1000.00"), model, new BigDecimal(payoutValue),
                CampaignStatus.ACTIVE, 10L, "https://brand.ma"
        );
    }
}
