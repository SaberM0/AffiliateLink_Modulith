package ma.youcode.affiliatelink.profile;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.Role;

import java.time.Instant;

/**
 * DTO public retourné après inscription d'un Publisher (sans mot de passe).
 */
public record PublisherDto(
        Long id,
        String email,
        String status,
        Role role,
        Instant createdAt,
        String firstName,
        String lastName,
        Niche niche,
        String bio,
        String country
) {
}
