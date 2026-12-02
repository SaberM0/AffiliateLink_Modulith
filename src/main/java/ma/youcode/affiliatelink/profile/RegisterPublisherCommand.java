package ma.youcode.affiliatelink.profile;

import ma.youcode.affiliatelink.common.Niche;

/**
 * Commande publique pour l'inscription d'un Publisher via ProfileApi.
 */
public record RegisterPublisherCommand(
        String email,
        String rawPassword,
        String firstName,
        String lastName,
        Niche niche,
        String bio,
        String country
) {
}
