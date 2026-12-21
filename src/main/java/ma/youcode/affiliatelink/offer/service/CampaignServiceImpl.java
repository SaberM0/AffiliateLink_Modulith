package ma.youcode.affiliatelink.offer.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.offer.api.CampaignPromotionStopped;
import ma.youcode.affiliatelink.offer.dto.request.CreateCampaignRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.dto.response.CampaignResponse;
import ma.youcode.affiliatelink.offer.entity.Campaign;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import ma.youcode.affiliatelink.offer.repository.OffreRepository;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * Implémentation du service CampaignService.
 * Gère le cycle de vie des campagnes publicitaires, leurs contraintes atomiques
 * et le contrôle de propriété des offres associées.
 */
@Service
@Transactional
public class CampaignServiceImpl implements CampaignService {

    private static final Logger log = LoggerFactory.getLogger(CampaignServiceImpl.class);

    private final CampaignRepository campaignRepository;
    private final OffreRepository offreRepository;
    private final CampaignMapper campaignMapper;
    private final ProfileApi profileApi;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher eventPublisher;

    public CampaignServiceImpl(CampaignRepository campaignRepository,
                               OffreRepository offreRepository,
                               CampaignMapper campaignMapper,
                               ProfileApi profileApi,
                               EntityManager entityManager,
                               ApplicationEventPublisher eventPublisher) {
        this.campaignRepository = campaignRepository;
        this.offreRepository = offreRepository;
        this.campaignMapper = campaignMapper;
        this.profileApi = profileApi;
        this.entityManager = entityManager;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public CampaignResponse createCampaign(Long offreId,
                                           CreateCampaignRequest request,
                                           Long authenticatedAdvertiserId) {
        log.info("Création d'une campagne pour l'offre ID : {} par l'advertiser ID : {}",
                offreId, authenticatedAdvertiserId);

        Offre offre = offreRepository.findById(offreId)
                .orElseThrow(() -> new ResourceNotFoundException("Offre", offreId));

        if (!Objects.equals(offre.getAdvertiserId(), authenticatedAdvertiserId)) {
            log.warn("Création de campagne refusée : l'advertiser ID {} n'est pas propriétaire de l'offre {}",
                    authenticatedAdvertiserId, offreId);
            throw new AccessDeniedException("Vous ne pouvez créer une campagne que pour vos propres offres.");
        }

        if (!profileApi.isActive(offre.getAdvertiserId())) {
            log.warn("Création de campagne refusée : l'advertiser ID {} n'existe pas ou n'est pas actif",
                    offre.getAdvertiserId());
            throw new BusinessRuleViolationException(
                    "Seul un advertiser existant et actif peut créer une campagne. L'advertiser ID " +
                            offre.getAdvertiserId() + " n'est pas actif."
            );
        }

        Campaign campaign = new Campaign(
                offre,
                request.name(),
                request.startDate(),
                request.endDate(),
                request.budget(),
                request.payoutModel(),
                request.payoutValue()
        );

        Campaign savedCampaign = campaignRepository.save(campaign);
        log.info("Campagne créée avec succès, identifiant : {}, statut initial : {}",
                savedCampaign.getId(), savedCampaign.getStatus());

        return campaignMapper.toResponse(savedCampaign);
    }

    @Override
    public void updateCampaignStatus(Long campaignId,
                                     UpdateCampaignStatusRequest request,
                                     Long authenticatedAdvertiserId) {
        log.info("Demande de transition de statut pour la campagne ID {} vers {} par l'advertiser ID {}",
                campaignId, request.status(), authenticatedAdvertiserId);

        Campaign initialCampaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne", campaignId));
        Long offreId = initialCampaign.getOffre().getId();
        Long advertiserId = initialCampaign.getOffre().getAdvertiserId();

        if (!Objects.equals(advertiserId, authenticatedAdvertiserId)) {
            log.warn("Transition refusée : l'advertiser ID {} n'est pas propriétaire de la campagne {}",
                    authenticatedAdvertiserId, campaignId);
            throw new AccessDeniedException("Vous ne pouvez modifier le statut que des campagnes de vos propres offres.");
        }

        CampaignStatus targetStatus = request.status();
        if (targetStatus == CampaignStatus.ACTIVE && !profileApi.lockAdvertiserAndIsActive(advertiserId)) {
            throw new BusinessRuleViolationException("Seul un advertiser actif peut activer une campagne.");
        }

        offreRepository.findByIdForUpdate(offreId)
                .orElseThrow(() -> new ResourceNotFoundException("Offre", offreId));

        if (targetStatus == CampaignStatus.ACTIVE) {
            List<Campaign> campaigns = lockCampaigns(
                    campaignRepository.findCampaignIdsByOffreIdOrderByIdAsc(offreId)
            );
            Campaign campaign = campaigns.stream()
                    .filter(candidate -> candidate.getId().equals(campaignId))
                    .findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("Campagne", campaignId));

            if (!Objects.equals(campaign.getOffre().getAdvertiserId(), authenticatedAdvertiserId)) {
                throw new AccessDeniedException("Vous ne pouvez modifier le statut que des campagnes de vos propres offres.");
            }

            transitionCampaignStatus(campaign, targetStatus);
            for (Campaign activeCampaign : campaigns) {
                if (!activeCampaign.getId().equals(campaignId)
                        && activeCampaign.getStatus() == CampaignStatus.ACTIVE) {
                    log.info("Mise en pause automatique de la campagne active concurrente ID {} sur l'offre {}",
                            activeCampaign.getId(), offreId);
                    transitionCampaignStatus(activeCampaign, CampaignStatus.PAUSED);
                }
            }
            log.info("Transition de statut réussie pour la campagne ID {} : nouveau statut = {}",
                    campaignId, campaign.getStatus());
            return;
        }

        Campaign campaign = lockCampaign(campaignId);
        if (!Objects.equals(campaign.getOffre().getAdvertiserId(), authenticatedAdvertiserId)) {
            throw new AccessDeniedException("Vous ne pouvez modifier le statut que des campagnes de vos propres offres.");
        }
        transitionCampaignStatus(campaign, targetStatus);

        log.info("Transition de statut réussie pour la campagne ID {} : nouveau statut = {}",
                campaignId, campaign.getStatus());
    }

    @Override
    @Transactional(readOnly = true)
    public List<CampaignResponse> getActiveCampaigns() {
        log.debug("Récupération de toutes les campagnes actives");
        List<Campaign> activeCampaigns = campaignRepository.findByStatus(CampaignStatus.ACTIVE);
        return campaignMapper.toResponseList(activeCampaigns);
    }

    @Override
    public void pauseActiveCampaignsForAdvertiser(Long advertiserId) {
        log.info("Mise en pause de toutes les campagnes actives de l'advertiser suspendu ID : {}", advertiserId);

        if (profileApi.lockAdvertiserAndIsActive(advertiserId)) {
            log.info("Événement ProfileSuspended ignoré : l'advertiser {} est de nouveau actif", advertiserId);
            return;
        }

        List<Long> offreIds = offreRepository.findByAdvertiserId(advertiserId).stream()
                .map(Offre::getId)
                .sorted()
                .toList();
        for (Long offreId : offreIds) {
            offreRepository.findByIdForUpdate(offreId)
                    .orElseThrow(() -> new ResourceNotFoundException("Offre", offreId));
        }

        List<Long> campaignIds = offreIds.stream()
                .flatMap(offreId -> campaignRepository.findCampaignIdsByOffreIdAndStatusOrderByIdAsc(
                        offreId, CampaignStatus.ACTIVE
                ).stream())
                .sorted()
                .toList();
        List<Campaign> activeCampaigns = lockCampaigns(campaignIds);

        for (Campaign campaign : activeCampaigns) {
            if (campaign.getStatus() == CampaignStatus.ACTIVE
                    && Objects.equals(campaign.getOffre().getAdvertiserId(), advertiserId)) {
                log.info("Campagne ID {} mise en pause suite à la suspension de l'annonceur", campaign.getId());
                transitionCampaignStatus(campaign, CampaignStatus.PAUSED);
            }
        }

        log.info("[NOTIFICATION EMAIL] Notification aux publishers pour l'annonceur ID {} : {} campagne(s) mise(s) en pause.",
                advertiserId, activeCampaigns.size());
    }

    @Override
    public void pauseCampaignForBudgetExhaustion(Long campaignId) {
        Campaign campaign = lockCampaign(campaignId);
        if (campaign.getStatus() != CampaignStatus.ACTIVE) {
            return;
        }

        transitionCampaignStatus(campaign, CampaignStatus.PAUSED);
    }

    private void transitionCampaignStatus(Campaign campaign, CampaignStatus targetStatus) {
        CampaignStatus previousStatus = campaign.getStatus();
        campaign.changeStatus(targetStatus);
        campaignRepository.save(campaign);

        if (previousStatus != targetStatus
                && (targetStatus == CampaignStatus.PAUSED || targetStatus == CampaignStatus.ARCHIVED)) {
            eventPublisher.publishEvent(new CampaignPromotionStopped(campaign.getId()));
        }
    }

    private List<Campaign> lockCampaigns(List<Long> campaignIds) {
        return campaignIds.stream()
                .distinct()
                .sorted()
                .map(this::lockCampaign)
                .toList();
    }

    private Campaign lockCampaign(Long campaignId) {
        Campaign campaign = campaignRepository.findByIdForUpdate(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne", campaignId));
        entityManager.refresh(campaign, LockModeType.PESSIMISTIC_WRITE);
        return campaign;
    }
}
