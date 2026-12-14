package ma.youcode.affiliatelink.affiliate.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Entité représentant un clic enregistré sur un lien d'affiliation.
 * L'adresse IP n'est jamais stockée en clair : seul son condensat SHA-256 salé est conservé.
 */
@Entity
@Table(
        name = "affiliate_click",
        indexes = {
                @Index(name = "ix_click_part_ip_billable_time", columnList = "participation_id, ip_hash, billable, created_at"),
                @Index(name = "ix_click_campaign", columnList = "campaign_id"),
                @Index(name = "uq_click_click_id", columnList = "click_id", unique = true)
        }
)
public class Click {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "participation_id", nullable = false)
    private UUID participationId;

    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Column(name = "advertiser_id", nullable = false)
    private Long advertiserId;

    @Column(name = "ip_hash", nullable = false, length = 64)
    private String ipHash;

    @Column(name = "click_id", nullable = false)
    private UUID clickId;

    @Column(name = "billable", nullable = false)
    private boolean billable;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected Click() {
    }

    public Click(UUID participationId,
                 Long campaignId,
                 Long advertiserId,
                 String ipHash,
                 UUID clickId,
                 boolean billable,
                 Instant createdAt) {
        this.participationId = participationId;
        this.campaignId = campaignId;
        this.advertiserId = advertiserId;
        this.ipHash = ipHash;
        this.clickId = clickId;
        this.billable = billable;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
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

    public String getIpHash() {
        return ipHash;
    }

    public UUID getClickId() {
        return clickId;
    }

    public boolean isBillable() {
        return billable;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
