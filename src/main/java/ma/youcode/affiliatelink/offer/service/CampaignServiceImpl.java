package ma.youcode.affiliatelink.offer.service;

import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Implémentation du service CampaignService.
 * Gère le cycle de vie des campagnes publicitaires et leurs contraintes atomiques.
 */
@Service
@Transactional
public class CampaignServiceImpl implements CampaignService {

    private static final Logger log = LoggerFactory.getLogger(CampaignServiceImpl.class);

    private final CampaignRepository campaignRepository;
    private final OffreRepository offreRepository;
    private final CampaignMapper campaignMapper;
    private final ProfileApi profileApi;

    public CampaignServiceImpl(CampaignRepository campaignRepository,
                               OffreRepository offreRepository,
                               CampaignMapper campaignMapper,
                               ProfileApi profileApi) {
        this.campaignRepository = campaignRepository;
        this.offreRepository = offreRepository;
        this.campaignMapper = campaignMapper;
        this.profileApi = profileApi;
    }

    @Override
    public CampaignResponse createCampaign(Long offreId, CreateCampaignRequest request) {
        log.info("Création d'une campagne pour l'offre ID : {}", offreId);

        Offre offre = offreRepository.findById(offreId)
                .orElseThrow(() -> new ResourceNotFoundException("Offre", offreId));

        // Règle de gestion : Seul un advertiser existant et actif peut créer une campagne
        if (!profileApi.isActive(offre.getAdvertiserId())) {
            log.warn("Création de campagne refusée : l'advertiser ID {} n'existe pas ou n'est pas actif",
                    offre.getAdvertiserId());
            throw new BusinessRuleViolationException(
                    "Seul un advertiser existant et actif peut créer une campagne. L'advertiser ID " +
                            offre.getAdvertiserId() + " n'est pas actif."
            );
        }

        // Création de l'entité (les validations métier de dates, budget, payout sont exécutées dans le constructeur)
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
    public void updateCampaignStatus(Long campaignId, UpdateCampaignStatusRequest request) {
        log.info("Demande de transition de statut pour la campagne ID {} vers {}", campaignId, request.status());

        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne", campaignId));

        CampaignStatus targetStatus = request.status();

        // Règle métier : Une seule campagne active par offre
        // "activer une campagne met automatiquement en pause celle qui était active sur la même offre"
        // "L'activation d'une campagne (mise en pause de l'ancienne active, puis activation de la nouvelle) est atomique"
        if (targetStatus == CampaignStatus.ACTIVE) {
            Optional<Campaign> currentlyActive = campaignRepository.findByOffreIdAndStatus(
                    campaign.getOffre().getId(), CampaignStatus.ACTIVE
            );

            currentlyActive.ifPresent(activeCampaign -> {
                if (!activeCampaign.getId().equals(campaign.getId())) {
                    log.info("Mise en pause automatique de la campagne active concurrente ID {} sur l'offre {}",
                            activeCampaign.getId(), campaign.getOffre().getId());
                    activeCampaign.changeStatus(CampaignStatus.PAUSED);
                    campaignRepository.save(activeCampaign);
                }
            });
        }

        // Délégation du changement de statut à l'entité (applique machine à états et vérification date d'expiration)
        campaign.changeStatus(targetStatus);
        campaignRepository.save(campaign);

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

        List<Campaign> activeCampaigns = campaignRepository.findActiveCampaignsByAdvertiserId(
                advertiserId, CampaignStatus.ACTIVE
        );

        for (Campaign c : activeCampaigns) {
            log.info("Campagne ID {} mise en pause suite à la suspension de l'annonceur", c.getId());
            c.changeStatus(CampaignStatus.PAUSED);
            campaignRepository.save(c);
        }

        // Simulation de la notification aux publishers (envoi d'emails)
        log.info("[NOTIFICATION EMAIL] Envoi d'une notification aux publishers : " +
                "Arrêt du partage des liens pour l'annonceur suspendu (ID: {}). {} campagne(s) mise(s) en pause.",
                advertiserId, activeCampaigns.size());
    }
}
