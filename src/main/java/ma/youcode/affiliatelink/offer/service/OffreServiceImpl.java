package ma.youcode.affiliatelink.offer.service;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.response.OffreDetailResponse;
import ma.youcode.affiliatelink.offer.dto.response.OffreResponse;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.Tag;
import ma.youcode.affiliatelink.offer.mapper.OffreMapper;
import ma.youcode.affiliatelink.offer.repository.OffreRepository;
import ma.youcode.affiliatelink.offer.repository.OffreSpecifications;
import ma.youcode.affiliatelink.offer.repository.TagRepository;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Implémentation du service OffreService.
 * Découplage strict : communique avec le module profile UNIQUEMENT via ProfileApi,
 * et vérifie la propriété des données (protection IDOR).
 */
@Service
@Transactional
public class OffreServiceImpl implements OffreService {

    private static final Logger log = LoggerFactory.getLogger(OffreServiceImpl.class);

    private final OffreRepository offreRepository;
    private final TagRepository tagRepository;
    private final OffreMapper offreMapper;
    private final ProfileApi profileApi;

    public OffreServiceImpl(OffreRepository offreRepository,
                            TagRepository tagRepository,
                            OffreMapper offreMapper,
                            ProfileApi profileApi) {
        this.offreRepository = offreRepository;
        this.tagRepository = tagRepository;
        this.offreMapper = offreMapper;
        this.profileApi = profileApi;
    }

    @Override
    public OffreResponse createOffre(CreateOffreRequest request, Long authenticatedAdvertiserId) {
        log.info("Création d'une nouvelle offre par l'advertiser ID : {}", authenticatedAdvertiserId);

        if (!Objects.equals(request.advertiserId(), authenticatedAdvertiserId)) {
            log.warn("Tentative IDOR : l'advertiser ID {} a tenté de créer une offre au nom de l'ID {}",
                    authenticatedAdvertiserId, request.advertiserId());
            throw new AccessDeniedException("Vous ne pouvez créer une offre que pour votre propre compte.");
        }

        if (!profileApi.isActive(authenticatedAdvertiserId)) {
            log.warn("Création d'offre refusée : l'advertiser ID {} n'existe pas ou n'est pas actif",
                    authenticatedAdvertiserId);
            throw new BusinessRuleViolationException(
                    "Seul un advertiser existant et actif peut créer une offre. L'identifiant " +
                            authenticatedAdvertiserId + " est inexistant ou non actif."
            );
        }

        Offre offre = new Offre(
                authenticatedAdvertiserId,
                request.title(),
                request.description(),
                request.landingUrl(),
                request.niche()
        );

        if (request.tags() != null && !request.tags().isEmpty()) {
            offre.setTags(resolveTags(request.tags()));
        }

        Offre savedOffre = offreRepository.save(offre);
        log.info("Offre créée avec succès, identifiant : {}", savedOffre.getId());
        return offreMapper.toResponse(savedOffre);
    }

    @Override
    @Transactional(readOnly = true)
    public OffreDetailResponse getOffreById(Long id) {
        log.debug("Consultation de l'offre détaillée avec ses campagnes pour l'ID : {}", id);
        Offre offre = offreRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Offre", id));
        return offreMapper.toDetailResponse(offre);
    }

    @Override
    public OffreResponse updateOffre(Long id, UpdateOffreRequest request, Long authenticatedAdvertiserId) {
        log.info("Modification de l'offre ID : {} par l'advertiser ID : {}", id, authenticatedAdvertiserId);
        Offre offre = offreRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Offre", id));

        if (!Objects.equals(offre.getAdvertiserId(), authenticatedAdvertiserId)) {
            log.warn("Modification refusée : l'advertiser ID {} n'est pas propriétaire de l'offre {}",
                    authenticatedAdvertiserId, id);
            throw new AccessDeniedException("Vous ne pouvez modifier que vos propres offres.");
        }

        offre.setTitle(request.title());
        offre.setDescription(request.description());
        offre.setLandingUrl(request.landingUrl());
        offre.setNiche(request.niche());

        if (request.tags() != null) {
            offre.setTags(resolveTags(request.tags()));
        }

        Offre updated = offreRepository.save(offre);
        log.info("Offre ID {} modifiée avec succès", id);
        return offreMapper.toResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OffreResponse> searchOffres(Niche niche, Long advertiserId, String tag, String keyword, Pageable pageable) {
        log.debug("Recherche d'offres avec critères : niche={}, advertiserId={}", niche, advertiserId);

        return offreRepository
                .findAll(OffreSpecifications.withCriteria(niche, advertiserId, tag, keyword), pageable)
                .map(offreMapper::toResponse);
    }

    private Set<Tag> resolveTags(Set<String> tagNames) {
        Set<Tag> tags = new HashSet<>();
        for (String tagName : tagNames) {
            if (tagName == null || tagName.isBlank()) {
                continue;
            }
            String normalizedName = tagName.trim().toLowerCase();
            Tag tag = tagRepository.findByName(normalizedName)
                    .orElseGet(() -> tagRepository.save(new Tag(normalizedName)));
            tags.add(tag);
        }
        return tags;
    }
}
