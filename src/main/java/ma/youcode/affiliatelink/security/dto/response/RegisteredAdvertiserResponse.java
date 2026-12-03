package ma.youcode.affiliatelink.security.dto.response;

import ma.youcode.affiliatelink.common.Role;

/**
 * Réponse lors de l'inscription d'un Advertiser (sans mot de passe).
 */
public record RegisteredAdvertiserResponse(
        Long id,
        String email,
        String companyName,
        String sector,
        String website,
        String status,
        Role role
) {
}
