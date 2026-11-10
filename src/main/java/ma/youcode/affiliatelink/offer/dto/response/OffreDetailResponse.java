package ma.youcode.affiliatelink.offer.dto.response;

import ma.youcode.affiliatelink.common.Niche;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * DTO de sortie sous forme de Record représentant une offre détaillée avec la liste de ses campagnes.
 */
public record OffreDetailResponse(
        Long id,
        Long advertiserId,
        String title,
        String description,
        String landingUrl,
        Niche niche,
        Instant createdAt,
        Set<String> tags,
        List<CampaignResponse> campaigns
) {}
