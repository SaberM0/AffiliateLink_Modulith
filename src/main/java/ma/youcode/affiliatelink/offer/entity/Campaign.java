package ma.youcode.affiliatelink.offer.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Entité représentant une Campagne liée à une Offre.
 * Portée des règles métier :
 * - Une campagne est créée en DRAFT.
 * - Transitions autorisées (DRAFT->ACTIVE, ACTIVE->PAUSED/ENDED, PAUSED->ACTIVE/ENDED, ENDED->aucune).
 * - Une campagne dont la date de fin est dépassée ne peut pas être activée.
 * - La date de fin d'une campagne est postérieure à sa date de début.
 * - Le budget est strictement positif.
 */
@Entity
@Table(name = "offer_campaigns")
public class Campaign {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "offre_id", nullable = false)
    private Offre offre;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "budget", nullable = false, precision = 12, scale = 2)
    private BigDecimal budget;

    @Enumerated(EnumType.STRING)
    @Column(name = "payout_model", nullable = false, length = 50)
    private PayoutModel payoutModel;

    @Column(name = "payout_value", nullable = false, precision = 12, scale = 2)
    private BigDecimal payoutValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private CampaignStatus status;

    public Campaign() {
        this.status = CampaignStatus.DRAFT;
    }

    public Campaign(Offre offre, String name, LocalDate startDate, LocalDate endDate,
                    BigDecimal budget, PayoutModel payoutModel, BigDecimal payoutValue) {
        this();
        validateDatesAndBudget(startDate, endDate, budget, payoutModel, payoutValue);
        this.offre = offre;
        this.name = name;
        this.startDate = startDate;
        this.endDate = endDate;
        this.budget = budget;
        this.payoutModel = payoutModel;
        this.payoutValue = payoutValue;
    }

    /**
     * Valide les règles métier lors de la création ou modification des paramètres d'une campagne.
     */
    public static void validateDatesAndBudget(LocalDate startDate, LocalDate endDate, BigDecimal budget,
                                              PayoutModel payoutModel, BigDecimal payoutValue) {
        if (startDate == null || endDate == null) {
            throw new BusinessRuleViolationException("Les dates de début et de fin sont obligatoires.");
        }
        if (!endDate.isAfter(startDate)) {
            throw new BusinessRuleViolationException("La date de fin de la campagne doit être postérieure à sa date de début.");
        }
        if (budget == null || budget.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleViolationException("Le budget de la campagne doit être strictement positif (> 0).");
        }
        if (payoutModel == null || payoutValue == null) {
            throw new BusinessRuleViolationException("Le modèle et le montant de rémunération sont obligatoires.");
        }

        switch (payoutModel) {
            case CPC, CPL, CPA_FIXED -> {
                if (payoutValue.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new BusinessRuleViolationException("Pour le modèle " + payoutModel + ", le montant doit être strictement positif (> 0).");
                }
            }
            case CPA_PERCENT -> {
                if (payoutValue.compareTo(BigDecimal.ZERO) < 0 || payoutValue.compareTo(new BigDecimal("100")) > 0) {
                    throw new BusinessRuleViolationException("Pour le modèle CPA_PERCENT, le pourcentage doit être compris entre 0 et 100.");
                }
            }
        }
    }

    /**
     * Règle métier : transition de statut portée par l'entité.
     * Une campagne dont la date de fin est dépassée ne peut pas être activée.
     */
    public void changeStatus(CampaignStatus targetStatus) {
        // Valide les transitions autorisées de la machine à états
        this.status.validateTransition(targetStatus);

        // Règle spécifique à l'activation
        if (targetStatus == CampaignStatus.ACTIVE && this.endDate != null && this.endDate.isBefore(LocalDate.now())) {
            throw new BusinessRuleViolationException("Une campagne dont la date de fin est dépassée ne peut pas être activée.");
        }

        this.status = targetStatus;
    }

    // Getters et Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Offre getOffre() {
        return offre;
    }

    public void setOffre(Offre offre) {
        this.offre = offre;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public BigDecimal getBudget() {
        return budget;
    }

    public void setBudget(BigDecimal budget) {
        this.budget = budget;
    }

    public PayoutModel getPayoutModel() {
        return payoutModel;
    }

    public void setPayoutModel(PayoutModel payoutModel) {
        this.payoutModel = payoutModel;
    }

    public BigDecimal getPayoutValue() {
        return payoutValue;
    }

    public void setPayoutValue(BigDecimal payoutValue) {
        this.payoutValue = payoutValue;
    }

    public CampaignStatus getStatus() {
        return status;
    }

    public void setStatus(CampaignStatus status) {
        this.status = status;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Campaign campaign)) return false;
        return Objects.equals(id, campaign.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
