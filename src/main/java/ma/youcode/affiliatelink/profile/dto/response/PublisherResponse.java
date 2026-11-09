package ma.youcode.affiliatelink.profile.dto.response;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.entity.Publisher;

import java.time.Instant;

/**
 * DTO de sortie sous forme de Record pour un Publisher.
 * Conformément aux exigences du brief : les entités JPA ne sont jamais exposées directement par l'API.
 */
public record PublisherResponse(
        Long id,
        String email,
        ProfileStatus status,
        Instant createdAt,
        String firstName,
        String lastName,
        Niche niche,
        String bio,
        String country
) {
    /**
     * Méthode de fabrique statique (mapper) pour convertir l'entité Publisher en PublisherResponse.
     */
    public static PublisherResponse fromEntity(Publisher publisher) {
        return new PublisherResponse(
                publisher.getId(),
                publisher.getEmail(),
                publisher.getStatus(),
                publisher.getCreatedAt(),
                publisher.getFirstName(),
                publisher.getLastName(),
                publisher.getNiche(),
                publisher.getBio(),
                publisher.getCountry()
        );
    }
}
