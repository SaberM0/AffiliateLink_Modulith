package ma.youcode.affiliatelink.offer.repository;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.Tag;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Specifications JPA pour la recherche d'offres (niche, advertiser, tag, mot-clé).
 */
public final class OffreSpecifications {

    private OffreSpecifications() {
    }

    public static Specification<Offre> withCriteria(Niche niche, Long advertiserId, String tag, String keyword) {
        return (root, query, cb) -> {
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
    }
}
