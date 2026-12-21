package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.api.ConversionResponse;
import ma.youcode.affiliatelink.affiliate.api.ConversionType;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Conversion;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ConversionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.web.PostbackRequest;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Service gérant l'enregistrement des conversions déclarées par postback.
 */
@Service
@Transactional
public class ConversionService {

    private static final Duration ATTRIBUTION_WINDOW = Duration.ofDays(30);

    private final ConversionRepository conversionRepository;
    private final ClickRepository clickRepository;
    private final ParticipationRepository participationRepository;
    private final OfferApi offerApi;
    private final ProfileApi profileApi;
    private final BudgetService budgetService;
    private final CommissionService commissionService;
    private final Clock clock;

    @Autowired
    public ConversionService(ConversionRepository conversionRepository,
                             ClickRepository clickRepository,
                             ParticipationRepository participationRepository,
                             OfferApi offerApi,
                             ProfileApi profileApi,
                             BudgetService budgetService,
                             CommissionService commissionService) {
        this(conversionRepository, clickRepository, participationRepository, offerApi,
                profileApi, budgetService, commissionService, Clock.systemUTC());
    }

    ConversionService(ConversionRepository conversionRepository,
                      ClickRepository clickRepository,
                      ParticipationRepository participationRepository,
                      OfferApi offerApi,
                      ProfileApi profileApi,
                      BudgetService budgetService,
                      CommissionService commissionService,
                      Clock clock) {
        this.conversionRepository = conversionRepository;
        this.clickRepository = clickRepository;
        this.participationRepository = participationRepository;
        this.offerApi = offerApi;
        this.profileApi = profileApi;
        this.budgetService = budgetService;
        this.commissionService = commissionService;
        this.clock = clock;
    }

    public PostbackResult register(Long advertiserId, PostbackRequest request) {
        String normalizedOrderId = request.orderId().trim();

        Optional<Conversion> existing = conversionRepository.findByAdvertiserIdAndOrderId(advertiserId, normalizedOrderId);
        if (existing.isPresent()) {
            return new PostbackResult(toResponse(existing.get()), false);
        }

        Click click = clickRepository.findByClickId(request.clickId())
                .orElseThrow(() -> new ParticipationException(
                        HttpStatus.NOT_FOUND,
                        "CLICK_NOT_FOUND",
                        "Le clic demandé n'existe pas."
                ));

        if (!Objects.equals(click.getAdvertiserId(), advertiserId)) {
            throw new ParticipationException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_CAMPAIGN",
                    "Une marque ne peut déclarer une conversion que sur ses propres campagnes."
            );
        }

        boolean advertiserActive = profileApi.lockAdvertiserAndIsActive(advertiserId);
        existing = conversionRepository.findByAdvertiserIdAndOrderId(advertiserId, normalizedOrderId);
        if (existing.isPresent()) {
            return new PostbackResult(toResponse(existing.get()), false);
        }
        if (!advertiserActive) {
            throw new ParticipationException(
                    HttpStatus.CONFLICT,
                    "ADVERTISER_NOT_ACTIVE",
                    "Un advertiser suspendu ne peut pas déclarer une nouvelle conversion."
            );
        }

        Instant now = Instant.now(clock);
        if (click.getCreatedAt().isBefore(now.minus(ATTRIBUTION_WINDOW))) {
            throw new ParticipationException(
                    HttpStatus.CONFLICT,
                    "ATTRIBUTION_WINDOW_EXPIRED",
                    "La fenêtre d'attribution de 30 jours est dépassée."
            );
        }

        CampaignDto campaign = offerApi.lockCampaignForUpdate(click.getCampaignId())
                .orElseThrow(() -> new ParticipationException(
                        HttpStatus.NOT_FOUND,
                        "CAMPAIGN_NOT_FOUND",
                        "La campagne associée au clic est introuvable."
                ));

        if (!campaign.isActive()) {
            throw new ParticipationException(
                    HttpStatus.CONFLICT,
                    "CAMPAIGN_NOT_ACTIVE",
                    "Une nouvelle conversion ne peut pas être déclarée sur une campagne inactive."
            );
        }

        if (!isCompatible(request.type(), campaign)) {
            throw new ParticipationException(
                    HttpStatus.CONFLICT,
                    "INCOMPATIBLE_CONVERSION_TYPE",
                    "Le type de conversion ne correspond pas au modèle de rémunération de la campagne."
            );
        }

        if (campaign.isCpaPercent() && request.amount() == null) {
            throw new ParticipationException(
                    HttpStatus.BAD_REQUEST,
                    "ORDER_AMOUNT_REQUIRED",
                    "Le montant de la commande est obligatoire pour une campagne au pourcentage."
            );
        }

        Participation participation = participationRepository.findById(click.getParticipationId())
                .orElseThrow(() -> new ParticipationException(
                        HttpStatus.NOT_FOUND,
                        "PARTICIPATION_NOT_FOUND",
                        "La participation associée au clic est introuvable."
                ));

        BigDecimal commissionAmount = commissionService.calculateAmount(campaign, request.amount());
        budgetService.reserveForPostback(campaign, commissionAmount);

        Conversion saved = conversionRepository.save(new Conversion(
                click.getClickId(),
                participation.getId(),
                campaign.id(),
                advertiserId,
                participation.getPublisherId(),
                normalizedOrderId,
                request.type(),
                request.amount(),
                now
        ));

        commissionService.createCommissionForConversion(saved, commissionAmount);

        return new PostbackResult(toResponse(saved), true);
    }

    private static boolean isCompatible(ConversionType type, CampaignDto campaign) {
        if (campaign.isCpl()) {
            return type == ConversionType.LEAD;
        }
        if (campaign.isCpaFixed() || campaign.isCpaPercent()) {
            return type == ConversionType.SALE;
        }
        return false;
    }

    private static ConversionResponse toResponse(Conversion conversion) {
        return new ConversionResponse(
                conversion.getId(),
                conversion.getClickId(),
                conversion.getCampaignId(),
                conversion.getParticipationId(),
                conversion.getOrderId(),
                conversion.getConversionType(),
                conversion.getCreatedAt()
        );
    }

    public record PostbackResult(ConversionResponse response, boolean created) {
    }
}
