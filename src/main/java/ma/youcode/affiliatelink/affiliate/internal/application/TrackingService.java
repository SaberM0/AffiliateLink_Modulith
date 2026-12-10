package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.domain.ParticipationStatus;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
@Transactional
public class TrackingService {

    private static final Duration BILLABLE_CLICK_WINDOW = Duration.ofMinutes(10);

    private final ParticipationRepository participationRepository;
    private final ClickRepository clickRepository;
    private final OfferApi offerApi;
    private final AffiliateProperties affiliateProperties;

    public TrackingService(ParticipationRepository participationRepository,
                           ClickRepository clickRepository,
                           OfferApi offerApi,
                           AffiliateProperties affiliateProperties) {
        this.participationRepository = participationRepository;
        this.clickRepository = clickRepository;
        this.offerApi = offerApi;
        this.affiliateProperties = affiliateProperties;
    }

    public RedirectInfo registerClick(String affiliateCode, String rawIpAddress) {
        Participation participation = participationRepository.findByAffiliateCode(affiliateCode)
                .orElseThrow(() -> new ParticipationException(
                        HttpStatus.NOT_FOUND,
                        "PARTICIPATION_NOT_FOUND",
                        "La participation demandée n'existe pas."
                ));

        if (participation.getStatus() != ParticipationStatus.ACTIVE) {
            throw new ParticipationException(
                    HttpStatus.NOT_FOUND,
                    "PARTICIPATION_DISABLED",
                    "La participation est désactivée."
            );
        }

        CampaignDto campaign = offerApi.getCampaign(participation.getCampaignId())
                .orElseThrow(() -> new ParticipationException(
                        HttpStatus.NOT_FOUND,
                        "CAMPAIGN_NOT_FOUND",
                        "La campagne demandée n'existe pas."
                ));

        if (!campaign.isActive()) {
            throw new ParticipationException(
                    HttpStatus.NOT_FOUND,
                    "CAMPAIGN_NOT_ACTIVE",
                    "La campagne n'est pas active."
            );
        }

        String ipHash = hashIpAddress(rawIpAddress);
        Instant now = Instant.now();
        
        boolean billable = clickRepository
                .findFirstByParticipationIdAndIpHashAndCreatedAtAfter(
                        participation.getId(),
                        ipHash,
                        now.minus(BILLABLE_CLICK_WINDOW)
                )
                .isEmpty();

        // ✅ CORRECTION ICI : on met null pour l'ID, Hibernate le générera
        Click click = clickRepository.save(new Click(
                null, 
                participation.getId(),
                campaign.id(),
                campaign.advertiserId(),
                ipHash,
                UUID.randomUUID(), // Le clickId (token public) est généré par notre code
                billable,
                now
        ));

        return new RedirectInfo(campaign.destinationUrl(), click.getClickId());
    }

    private String hashIpAddress(String rawIpAddress) {
        String value = rawIpAddress + ":" + affiliateProperties.getIpPepper();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    public record RedirectInfo(String destinationUrl, UUID clickId) {
    }
}