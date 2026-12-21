package ma.youcode.affiliatelink.affiliate.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Entité représentant une commission générée par un clic facturable (CPC) ou une conversion (CPL/CPA).
 */
@Entity
@Table(
        name = "affiliate_commission",
        indexes = {
                @Index(name = "idx_commission_campaign", columnList = "campaign_id"),
                @Index(name = "idx_commission_participation", columnList = "participation_id"),
                @Index(name = "idx_commission_publisher", columnList = "publisher_id"),
                @Index(name = "idx_commission_advertiser", columnList = "advertiser_id")
        }
)
public class Commission {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Column(name = "participation_id", nullable = false)
    private UUID participationId;

    @Column(name = "advertiser_id", nullable = false)
    private Long advertiserId;

    @Column(name = "publisher_id", nullable = false)
    private Long publisherId;

    @Column(name = "click_id", nullable = false)
    private UUID clickId;

    @Column(name = "conversion_id")
    private UUID conversionId;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private CommissionStatus status = CommissionStatus.EN_ATTENTE;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    protected Commission() {
    }

    public Commission(Long campaignId,
                      UUID participationId,
                      Long advertiserId,
                      Long publisherId,
                      UUID clickId,
                      UUID conversionId,
                      BigDecimal amount,
                      Instant createdAt) {
        this.campaignId = campaignId;
        this.participationId = participationId;
        this.advertiserId = advertiserId;
        this.publisherId = publisherId;
        this.clickId = clickId;
        this.conversionId = conversionId;
        this.amount = amount;
        this.status = CommissionStatus.EN_ATTENTE;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Long getCampaignId() {
        return campaignId;
    }

    public UUID getParticipationId() {
        return participationId;
    }

    public Long getAdvertiserId() {
        return advertiserId;
    }

    public Long getPublisherId() {
        return publisherId;
    }

    public UUID getClickId() {
        return clickId;
    }

    public UUID getConversionId() {
        return conversionId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public CommissionStatus getStatus() {
        return status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public void validate(Instant decidedAt) {
        ensurePending();
        this.status = CommissionStatus.VALIDEE;
        this.rejectionReason = null;
        this.decidedAt = decidedAt;
    }

    public void reject(String reason, Instant decidedAt) {
        ensurePending();
        this.status = CommissionStatus.REFUSEE;
        this.rejectionReason = reason;
        this.decidedAt = decidedAt;
    }

    private void ensurePending() {
        if (this.status != CommissionStatus.EN_ATTENTE) {
            throw new IllegalStatusTransitionException(
                    "Une commission déjà validée ou refusée ne peut plus changer de statut."
            );
        }
    }
}
