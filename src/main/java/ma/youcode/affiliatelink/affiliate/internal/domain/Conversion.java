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
import jakarta.persistence.UniqueConstraint;
import ma.youcode.affiliatelink.affiliate.api.ConversionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Entité représentant une conversion (inscription ou vente) déclarée par un advertiser.
 */
@Entity
@Table(
        name = "affiliate_conversion",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_conversion_advertiser_order", columnNames = {"advertiser_id", "order_id"})
        },
        indexes = {
                @Index(name = "idx_conversion_campaign", columnList = "campaign_id"),
                @Index(name = "idx_conversion_participation", columnList = "participation_id"),
                @Index(name = "idx_conversion_click", columnList = "click_id")
        }
)
public class Conversion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "click_id", nullable = false)
    private UUID clickId;

    @Column(name = "participation_id", nullable = false)
    private UUID participationId;

    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Column(name = "advertiser_id", nullable = false)
    private Long advertiserId;

    @Column(name = "publisher_id", nullable = false)
    private Long publisherId;

    @Column(name = "order_id", nullable = false, length = 150)
    private String orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "conversion_type", nullable = false, length = 30)
    private ConversionType conversionType;

    @Column(name = "order_amount", precision = 12, scale = 2)
    private BigDecimal orderAmount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Conversion() {
    }

    public Conversion(UUID clickId,
                      UUID participationId,
                      Long campaignId,
                      Long advertiserId,
                      Long publisherId,
                      String orderId,
                      ConversionType conversionType,
                      BigDecimal orderAmount,
                      Instant createdAt) {
        this.clickId = clickId;
        this.participationId = participationId;
        this.campaignId = campaignId;
        this.advertiserId = advertiserId;
        this.publisherId = publisherId;
        this.orderId = orderId;
        this.conversionType = conversionType;
        this.orderAmount = orderAmount;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getClickId() {
        return clickId;
    }

    public UUID getParticipationId() {
        return participationId;
    }

    public Long getCampaignId() {
        return campaignId;
    }

    public Long getAdvertiserId() {
        return advertiserId;
    }

    public Long getPublisherId() {
        return publisherId;
    }

    public String getOrderId() {
        return orderId;
    }

    public ConversionType getConversionType() {
        return conversionType;
    }

    public BigDecimal getOrderAmount() {
        return orderAmount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
