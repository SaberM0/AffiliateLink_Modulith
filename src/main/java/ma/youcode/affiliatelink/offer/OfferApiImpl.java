package ma.youcode.affiliatelink.offer;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import ma.youcode.affiliatelink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import ma.youcode.affiliatelink.offer.service.CampaignService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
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
    private final EntityManager entityManager;
    private final CampaignService campaignService;

    OfferApiImpl(CampaignRepository campaignRepository,
                 CampaignMapper campaignMapper,
                 EntityManager entityManager,
                 CampaignService campaignService) {
        this.campaignRepository = campaignRepository;
        this.campaignMapper = campaignMapper;
        this.entityManager = entityManager;
        this.campaignService = campaignService;
    }

    @Override
    public Optional<CampaignDto> getCampaign(Long campaignId) {
        log.debug("Récupération de la campagne {} via OfferApi", campaignId);
        return campaignRepository.findById(campaignId)
                .map(campaignMapper::toDto);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = false)
    public Optional<CampaignDto> lockCampaignForUpdate(Long campaignId) {
        return campaignRepository.findByIdForUpdate(campaignId)
                .map(campaign -> {
                    entityManager.refresh(campaign, LockModeType.PESSIMISTIC_WRITE);
                    return campaignMapper.toDto(campaign);
                });
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = false)
    public void pauseCampaignForBudgetExhaustion(Long campaignId) {
        campaignService.pauseCampaignForBudgetExhaustion(campaignId);
    }

    @Override
    public Page<CampaignDto> getCampaignsByAdvertiserId(Long advertiserId, Pageable pageable) {
        return campaignRepository.findAllByAdvertiserId(advertiserId, pageable)
                .map(campaignMapper::toDto);
    }
}
