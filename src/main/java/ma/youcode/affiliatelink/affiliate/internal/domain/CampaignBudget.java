package ma.youcode.affiliatelink.affiliate.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Suivi atomique du budget restant d'une campagne dans le module affiliate.
 */
@Entity
@Table(name = "affiliate_campaign_budget")
public class CampaignBudget {

    @Id
    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Column(name = "total_budget", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalBudget;

    @Column(name = "remaining_budget", nullable = false, precision = 12, scale = 2)
    private BigDecimal remainingBudget;

    @Column(name = "exhausted", nullable = false)
    private boolean exhausted;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CampaignBudget() {
    }

    public CampaignBudget(Long campaignId, BigDecimal totalBudget, Instant now) {
        this.campaignId = campaignId;
        this.totalBudget = totalBudget;
        this.remainingBudget = totalBudget;
        this.exhausted = false;
        this.updatedAt = now;
    }

    public boolean hasEnoughFor(BigDecimal amount) {
        return amount != null && remainingBudget.compareTo(amount) >= 0;
    }

    public void reserve(BigDecimal amount, Instant now) {
        this.remainingBudget = this.remainingBudget.subtract(amount);
        this.updatedAt = now;
    }

    public boolean isExhaustedForMinimumCost(BigDecimal minimumNextCost) {
        if (minimumNextCost == null || minimumNextCost.compareTo(BigDecimal.ZERO) <= 0) {
            return remainingBudget.compareTo(BigDecimal.ZERO) <= 0;
        }
        return remainingBudget.compareTo(minimumNextCost) < 0;
    }

    public void markExhausted(Instant now) {
        this.exhausted = true;
        this.updatedAt = now;
    }

    public void release(BigDecimal amount, Instant now) {
        BigDecimal restored = this.remainingBudget.add(amount);
        this.remainingBudget = restored.compareTo(this.totalBudget) > 0 ? this.totalBudget : restored;
        this.exhausted = false;
        this.updatedAt = now;
    }

    public Long getCampaignId() {
        return campaignId;
    }

    public BigDecimal getTotalBudget() {
        return totalBudget;
    }

    public BigDecimal getRemainingBudget() {
        return remainingBudget;
    }

    public boolean isExhausted() {
        return exhausted;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
