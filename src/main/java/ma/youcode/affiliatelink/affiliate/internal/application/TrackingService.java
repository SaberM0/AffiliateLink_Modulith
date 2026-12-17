package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.domain.ParticipationStatus;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Service gérant le suivi des clics et la préparation de la redirection vers l'offre.
 */
@Service
@Transactional
public class TrackingService {

    private static final Duration BILLABLE_CLICK_WINDOW = Duration.ofMinutes(10);

    private final ParticipationRepository participationRepository;
    private final ClickRepository clickRepository;
    private final OfferApi offerApi;
    private final AffiliateProperties affiliateProperties;
    private final CommissionService commissionService;
    private final ProfileApi profileApi;
    private final Clock clock;

    @Autowired
    public TrackingService(ParticipationRepository participationRepository,
                           ClickRepository clickRepository,
                           OfferApi offerApi,
                           AffiliateProperties affiliateProperties,
                           CommissionService commissionService,
                           ProfileApi profileApi) {
        this(participationRepository, clickRepository, offerApi, affiliateProperties,
                commissionService, profileApi, Clock.systemUTC());
    }

    TrackingService(ParticipationRepository participationRepository,
                    ClickRepository clickRepository,
                    OfferApi offerApi,
                    AffiliateProperties affiliateProperties,
                    CommissionService commissionService,
                    ProfileApi profileApi,
                    Clock clock) {
        this.participationRepository = participationRepository;
        this.clickRepository = clickRepository;
        this.offerApi = offerApi;
        this.affiliateProperties = affiliateProperties;
        this.commissionService = commissionService;
        this.profileApi = profileApi;
        this.clock = clock;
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

        CampaignDto campaignReference = offerApi.getCampaign(participation.getCampaignId())
                .orElseThrow(() -> new ParticipationException(
                        HttpStatus.NOT_FOUND,
                        "CAMPAIGN_NOT_FOUND",
                        "La campagne demandée n'existe pas."
                ));

        if (!profileApi.lockAdvertiserAndIsActive(campaignReference.advertiserId())) {
            throw new ParticipationException(
                    HttpStatus.NOT_FOUND,
                    "ADVERTISER_NOT_ACTIVE",
                    "L'advertiser n'existe pas ou n'est pas actif."
            );
        }

        CampaignDto campaign = offerApi.lockCampaignForUpdate(participation.getCampaignId())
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
        Instant now = Instant.now(clock);

        boolean recentBillableExists = clickRepository
                .existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(
                        participation.getId(),
                        ipHash,
                        now.minus(BILLABLE_CLICK_WINDOW)
                );

        boolean billable = !recentBillableExists;
        if (billable && campaign.isCpc()) {
            billable = commissionService.tryReserveForBillableClick(campaign);
        }

        Click click = clickRepository.save(new Click(
                participation.getId(),
                campaign.id(),
                campaign.advertiserId(),
                ipHash,
                UUID.randomUUID(),
                billable,
                now
        ));

        if (campaign.isCpc() && click.isBillable()) {
            commissionService.createForBillableClick(click, participation.getPublisherId(), campaign);
        }

        return new RedirectInfo(campaign.destinationUrl(), click.getClickId());
    }

    private String hashIpAddress(String rawIpAddress) {
        String normalizedIp = (rawIpAddress == null || rawIpAddress.isBlank()) ? "unknown" : rawIpAddress.trim();
        String value = normalizedIp + ":" + affiliateProperties.getIpPepper();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Algorithme SHA-256 indisponible.", exception);
        }
    }

    public record RedirectInfo(String destinationUrl, UUID clickId) {
    }
}
