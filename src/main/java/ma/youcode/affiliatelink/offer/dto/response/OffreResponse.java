package ma.youcode.affiliatelink.offer.dto.response;

import ma.youcode.affiliatelink.common.Niche;

import java.time.Instant;
import java.util.Set;

/**
 * DTO de sortie sous forme de Record représentant une offre.
 */
public record OffreResponse(
        Long id,
        Long advertiserId,
        String title,
        String description,
        String landingUrl,
        Niche niche,
        Instant createdAt,
        Set<String> tags
) {}
