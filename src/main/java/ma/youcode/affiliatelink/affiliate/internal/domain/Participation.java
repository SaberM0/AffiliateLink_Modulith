package ma.youcode.affiliatelink.affiliate.internal.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "affiliate_participation",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_affiliate_participation_publisher_campaign", columnNames = {"publisher_id", "campaign_id"}),
                @UniqueConstraint(name = "uk_affiliate_participation_affiliate_code", columnNames = "affiliate_code")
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

    public Participation() {}

    public Participation(Long publisherId, Long campaignId, String affiliateCode) {
        this.publisherId = publisherId;
        this.campaignId = campaignId;
        this.affiliateCode = affiliateCode;
        this.status = ParticipationStatus.ACTIVE;
        this.createdAt = Instant.now();
    }

    // 👇 CONSTRUCTEUR COMPLET (Sécurité anti-erreur de compilation)
    public Participation(UUID id, Long publisherId, Long campaignId, String affiliateCode, ParticipationStatus status, Instant createdAt) {
        this.id = id;
        this.publisherId = publisherId;
        this.campaignId = campaignId;
        this.affiliateCode = affiliateCode;
        this.status = status;
        this.createdAt = createdAt;
    }

    // GETTERS ET SETTERS
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Long getPublisherId() { return publisherId; }
    public void setPublisherId(Long publisherId) { this.publisherId = publisherId; }
    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }
    public String getAffiliateCode() { return affiliateCode; }
    public void setAffiliateCode(String affiliateCode) { this.affiliateCode = affiliateCode; }
    public ParticipationStatus getStatus() { return status; }
    public void setStatus(ParticipationStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    // BUILDER MANUEL
    public static ParticipationBuilder builder() { return new ParticipationBuilder(); }
    public static class ParticipationBuilder {
        private UUID id;
        private Long publisherId;
        private Long campaignId;
        private String affiliateCode;
        private ParticipationStatus status = ParticipationStatus.ACTIVE;
        private Instant createdAt = Instant.now();

        public ParticipationBuilder id(UUID id) { this.id = id; return this; }
        public ParticipationBuilder publisherId(Long publisherId) { this.publisherId = publisherId; return this; }
        public ParticipationBuilder campaignId(Long campaignId) { this.campaignId = campaignId; return this; }
        public ParticipationBuilder affiliateCode(String affiliateCode) { this.affiliateCode = affiliateCode; return this; }
        public ParticipationBuilder status(ParticipationStatus status) { this.status = status; return this; }
        public ParticipationBuilder createdAt(Instant createdAt) { this.createdAt = createdAt; return this; }

        public Participation build() {
            Participation p = new Participation();
            p.setId(id);
            p.setPublisherId(publisherId);
            p.setCampaignId(campaignId);
            p.setAffiliateCode(affiliateCode);
            p.setStatus(status);
            p.setCreatedAt(createdAt);
            return p;
        }
    }
}