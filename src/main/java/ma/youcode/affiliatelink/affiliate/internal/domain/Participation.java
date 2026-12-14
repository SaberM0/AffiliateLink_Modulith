package ma.youcode.affiliatelink.affiliate.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "affiliate_participation",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_affiliate_participation_publisher_campaign",
                        columnNames = {"publisher_id", "campaign_id"}
                ),
                @UniqueConstraint(
                        name = "uk_affiliate_participation_affiliate_code",
                        columnNames = "affiliate_code"
                )
        }
)
public class Participation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "publisher_id", nullable = false)
    private Long publisherId;

    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Column(name = "affiliate_code", nullable = false, length = 16)
    private String affiliateCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private ParticipationStatus status = ParticipationStatus.ACTIVE;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected Participation() {
    }

    public Participation(Long publisherId, Long campaignId, String affiliateCode) {
        this.publisherId = publisherId;
        this.campaignId = campaignId;
        this.affiliateCode = affiliateCode;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Long getPublisherId() {
        return publisherId;
    }

    public Long getCampaignId() {
        return campaignId;
    }

    public String getAffiliateCode() {
        return affiliateCode;
    }

    public ParticipationStatus getStatus() {
        return status;
    }

    public void setStatus(ParticipationStatus status) {
        this.status = status;
    }

    public void deactivate() {
        this.status = ParticipationStatus.DISABLED;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
