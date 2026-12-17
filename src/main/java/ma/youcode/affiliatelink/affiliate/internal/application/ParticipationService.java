package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.api.ParticipationResponse;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.domain.ParticipationStatus;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;

@Service
@Transactional
public class ParticipationService {

    private static final String CODE_CHARACTERS =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final int CODE_LENGTH = 16;
    private static final int MAX_CODE_ATTEMPTS = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ParticipationRepository participationRepository;
    private final ProfileApi profileApi;
    private final OfferApi offerApi;

    public ParticipationService(ParticipationRepository participationRepository,
                                ProfileApi profileApi,
                                OfferApi offerApi) {
        this.participationRepository = participationRepository;
        this.profileApi = profileApi;
        this.offerApi = offerApi;
    }

    public ParticipationResponse join(Long campaignId, Long publisherId) {
        if (!profileApi.isActive(publisherId)) {
            throw new ParticipationException(
                    HttpStatus.CONFLICT,
                    "PUBLISHER_NOT_ACTIVE",
                    "Le publisher n'existe pas ou n'est pas actif."
            );
        }

        var campaign = offerApi.lockCampaignForUpdate(campaignId)
                .orElseThrow(() -> new ParticipationException(
                        HttpStatus.NOT_FOUND,
                        "CAMPAIGN_NOT_FOUND",
                        "La campagne demandée n'existe pas."
                ));

        if (!campaign.isActive()) {
            throw new ParticipationException(
                    HttpStatus.CONFLICT,
                    "CAMPAIGN_NOT_ACTIVE",
                    "La campagne n'est pas active."
            );
        }

        if (participationRepository.existsByPublisherIdAndCampaignId(publisherId, campaignId)) {
            throw new ParticipationException(
                    HttpStatus.CONFLICT,
                    "ALREADY_PARTICIPATING",
                    "Le publisher participe déjà à cette campagne."
            );
        }

        String affiliateCode = generateAvailableCode();
        Participation participation = participationRepository.save(
                new Participation(publisherId, campaignId, affiliateCode)
        );

        return new ParticipationResponse(
                participation.getId(),
                participation.getAffiliateCode(),
                "/r/" + participation.getAffiliateCode()
        );
    }

    public void disableActiveForCampaign(Long campaignId) {
        var activeParticipations = participationRepository.findByCampaignIdAndStatus(
                campaignId, ParticipationStatus.ACTIVE
        );
        activeParticipations.forEach(Participation::deactivate);
        participationRepository.saveAll(activeParticipations);
    }

    private String generateAvailableCode() {
        for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
            String code = generateCode();
            if (!participationRepository.existsByAffiliateCode(code)) {
                return code;
            }
        }

        throw new ParticipationException(
                HttpStatus.CONFLICT,
                "AFFILIATE_CODE_GENERATION_FAILED",
                "Impossible de générer un code affilié unique après plusieurs tentatives."
        );
    }

    private static String generateCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_CHARACTERS.charAt(SECURE_RANDOM.nextInt(CODE_CHARACTERS.length())));
        }
        return code.toString();
    }
}
