package ma.youcode.affiliatelink.offer;

import ma.youcode.affiliatelink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Implémentation de l'API publique OfferApi.
 * Package-private : accessible uniquement dans le module offer.
 */
@Service
@Transactional(readOnly = true)
class OfferApiImpl implements OfferApi {

    private static final Logger log = LoggerFactory.getLogger(OfferApiImpl.class);

    private final CampaignRepository campaignRepository;
    private final CampaignMapper campaignMapper;

    OfferApiImpl(CampaignRepository campaignRepository, CampaignMapper campaignMapper) {
        this.campaignRepository = campaignRepository;
        this.campaignMapper = campaignMapper;
    }

    @Override
    public Optional<CampaignDto> getCampaign(Long campaignId) {
        log.debug("Récupération de la campagne {} via OfferApi", campaignId);
        return campaignRepository.findById(campaignId)
                .map(campaignMapper::toDto);
    }

    @Override
    public Page<CampaignDto> getCampaignsByAdvertiserId(Long advertiserId, Pageable pageable) {
        return campaignRepository.findAllByAdvertiserId(advertiserId, pageable)
                .map(campaignMapper::toDto);
    }
}
