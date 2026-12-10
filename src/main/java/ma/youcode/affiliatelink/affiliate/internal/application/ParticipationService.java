package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.api.ParticipationResponse;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.domain.ParticipationStatus;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;

@Service
@Transactional
public class ParticipationService {

    private final ParticipationRepository participationRepository;
    private final ProfileApi profileApi;
    private final OfferApi offerApi;
    
    private static final String ALPHANUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    public ParticipationService(ParticipationRepository participationRepository, ProfileApi profileApi, OfferApi offerApi) {
        this.participationRepository = participationRepository;
        this.profileApi = profileApi;
        this.offerApi = offerApi;
    }

    public ParticipationResponse join(Long campaignId, Long publisherId) {
        if (!profileApi.isActive(publisherId)) {
            throw new ParticipationException(HttpStatus.CONFLICT, "PUBLISHER_NOT_ACTIVE", "Le publisher n'est pas actif");
        }

        CampaignDto campaign = offerApi.getCampaign(campaignId)
                .orElseThrow(() -> new ParticipationException(HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND", "Campagne introuvable"));

        if (!campaign.isActive()) {
            throw new ParticipationException(HttpStatus.CONFLICT, "CAMPAIGN_NOT_ACTIVE", "La campagne n'est pas active");
        }

        if (participationRepository.existsByPublisherIdAndCampaignId(publisherId, campaignId)) {
            throw new ParticipationException(HttpStatus.CONFLICT, "ALREADY_PARTICIPATING", "Vous participez déjà à cette campagne");
        }

        String affiliateCode = generateUniqueCode();

        // Adaptation selon ton constructeur d'entité. Si tu utilises des setters, remplace ce bloc.
        Participation participation = Participation.builder()
                .publisherId(publisherId)
                .campaignId(campaignId)
                .affiliateCode(affiliateCode)
                .status(ParticipationStatus.ACTIVE)
                .createdAt(Instant.now())
                .build();

        Participation saved = participationRepository.save(participation);
        return new ParticipationResponse(saved.getId(), saved.getAffiliateCode(), "/r/" + saved.getAffiliateCode());
    }

    private String generateUniqueCode() {
        for (int i = 0; i < 5; i++) {
            StringBuilder sb = new StringBuilder(16);
            for (int j = 0; j < 16; j++) {
                sb.append(ALPHANUMERIC.charAt(RANDOM.nextInt(ALPHANUMERIC.length())));
            }
            String code = sb.toString();
            if (!participationRepository.existsByAffiliateCode(code)) return code;
        }
        throw new IllegalStateException("Impossible de générer un code unique");
    }
}