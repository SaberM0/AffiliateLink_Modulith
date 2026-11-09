package ma.youcode.affiliatelink.profile;

/**
 * DTO exposé publiquement par le module profile via ProfileApi.
 * Ne dépend d'aucune entité interne du module.
 */
public record AdvertiserDto(
        Long id,
        String email,
        String companyName,
        String sector,
        String website,
        boolean active
) {}
