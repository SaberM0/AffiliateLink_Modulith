package ma.youcode.affiliatelink.offer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

/**
 * API publique du module offer.
 * Exposée pour les futurs modules (comme le module affiliate).
 */
public interface OfferApi {

    /**
     * Récupère les informations d'une campagne par son identifiant.
     *
     * @param campaignId L'identifiant de la campagne.
     * @return Optional contenant CampaignDto si la campagne existe.
     */
    Optional<CampaignDto> getCampaign(Long campaignId);

    Optional<CampaignDto> lockCampaignForUpdate(Long campaignId);

    void pauseCampaignForBudgetExhaustion(Long campaignId);

    Page<CampaignDto> getCampaignsByAdvertiserId(Long advertiserId, Pageable pageable);
}
