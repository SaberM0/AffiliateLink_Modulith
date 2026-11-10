package ma.youcode.affiliatelink.offer.service;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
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
import ma.youcode.affiliatelink.offer.repository.TagRepository;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Implémentation du service OffreService.
 * Découplage strict : communique avec le module profile UNIQUEMENT via ProfileApi.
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
    public OffreResponse createOffre(CreateOffreRequest request) {
        log.info("Création d'une nouvelle offre pour l'advertiser ID : {}", request.advertiserId());

        // Règle de gestion : Seul un advertiser existant et actif peut créer une offre
        if (!profileApi.isActive(request.advertiserId())) {
            log.warn("Création d'offre refusée : l'advertiser ID {} n'existe pas ou n'est pas actif", request.advertiserId());
            throw new BusinessRuleViolationException(
                    "Seul un advertiser existant et actif peut créer une offre. L'identifiant " +
                            request.advertiserId() + " est inexistant ou non actif."
            );
        }

        Offre offre = new Offre(
                request.advertiserId(),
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
    public OffreResponse updateOffre(Long id, UpdateOffreRequest request) {
        log.info("Modification de l'offre ID : {}", id);
        Offre offre = offreRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Offre", id));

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
        log.debug("Recherche d'offres avec critères : niche={}, advertiserId={}, tag={}, keyword={}",
                niche, advertiserId, tag, keyword);

        Specification<Offre> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (niche != null) {
                predicates.add(cb.equal(root.get("niche"), niche));
            }
            if (advertiserId != null) {
                predicates.add(cb.equal(root.get("advertiserId"), advertiserId));
            }
            if (keyword != null && !keyword.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("title")), "%" + keyword.trim().toLowerCase() + "%"));
            }
            if (tag != null && !tag.isBlank()) {
                Join<Offre, Tag> tagsJoin = root.join("tags");
                predicates.add(cb.equal(cb.lower(tagsJoin.get("name")), tag.trim().toLowerCase()));
            }

            if (query != null) {
                query.distinct(true);
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return offreRepository.findAll(spec, pageable).map(offreMapper::toResponse);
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
