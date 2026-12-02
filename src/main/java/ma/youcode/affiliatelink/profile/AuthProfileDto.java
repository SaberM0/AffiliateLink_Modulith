package ma.youcode.affiliatelink.profile;

import ma.youcode.affiliatelink.common.Role;

/**
 * Projection publique des informations d'authentification d'un profil (exposée au module security).
 */
public record AuthProfileDto(
        Long id,
        String email,
        String passwordHash,
        Role role,
        boolean active
) {
}
