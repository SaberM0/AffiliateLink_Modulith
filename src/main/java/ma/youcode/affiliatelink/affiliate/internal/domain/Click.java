package ma.youcode.affiliatelink.affiliate.internal.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "affiliate_click",
        indexes = {
                @Index(name = "ix_click_part_ip_time", columnList = "participation_id, ip_hash, created_at"),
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

    public Click() {}

    // 👇 C'EST CE CONSTRUCTEUR QUI MANQUAIT POUR TON TRACKINGSERVICE
    public Click(UUID id, UUID participationId, Long campaignId, Long advertiserId, String ipHash, UUID clickId, boolean billable, Instant createdAt) {
        this.id = id;
        this.participationId = participationId;
        this.campaignId = campaignId;
        this.advertiserId = advertiserId;
        this.ipHash = ipHash;
        this.clickId = clickId;
        this.billable = billable;
        this.createdAt = createdAt;
    }

    // GETTERS ET SETTERS
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getParticipationId() { return participationId; }
    public void setParticipationId(UUID participationId) { this.participationId = participationId; }
    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }
    public Long getAdvertiserId() { return advertiserId; }
    public void setAdvertiserId(Long advertiserId) { this.advertiserId = advertiserId; }
    public String getIpHash() { return ipHash; }
    public void setIpHash(String ipHash) { this.ipHash = ipHash; }
    public UUID getClickId() { return clickId; }
    public void setClickId(UUID clickId) { this.clickId = clickId; }
    public boolean isBillable() { return billable; }
    public void setBillable(boolean billable) { this.billable = billable; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    // BUILDER MANUEL
    public static ClickBuilder builder() { return new ClickBuilder(); }
    public static class ClickBuilder {
        private UUID id;
        private UUID participationId;
        private Long campaignId;
        private Long advertiserId;
        private String ipHash;
        private UUID clickId;
        private boolean billable;
        private Instant createdAt = Instant.now();

        public ClickBuilder id(UUID id) { this.id = id; return this; }
        public ClickBuilder participationId(UUID participationId) { this.participationId = participationId; return this; }
        public ClickBuilder campaignId(Long campaignId) { this.campaignId = campaignId; return this; }
        public ClickBuilder advertiserId(Long advertiserId) { this.advertiserId = advertiserId; return this; }
        public ClickBuilder ipHash(String ipHash) { this.ipHash = ipHash; return this; }
        public ClickBuilder clickId(UUID clickId) { this.clickId = clickId; return this; }
        public ClickBuilder billable(boolean billable) { this.billable = billable; return this; }
        public ClickBuilder createdAt(Instant createdAt) { this.createdAt = createdAt; return this; }

        public Click build() {
            Click c = new Click();
            c.setId(id);
            c.setParticipationId(participationId);
            c.setCampaignId(campaignId);
            c.setAdvertiserId(advertiserId);
            c.setIpHash(ipHash);
            c.setClickId(clickId);
            c.setBillable(billable);
            c.setCreatedAt(createdAt);
            return c;
        }
    }
}