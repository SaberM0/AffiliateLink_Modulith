package ma.youcode.affiliatelink.profile;

import java.util.Optional;

/**
 * API publique du module profile, exposée aux autres modules Spring Modulith.
 * Permet de vérifier l'existence et le statut d'un advertiser sans accéder
 * directement aux entités internes du module profile.
 */
public interface ProfileApi {

    /**
     * Vérifie qu'un profil existe et que son statut est ACTIVE.
     *
     * @param profileId L'identifiant du profil à vérifier.
     * @return true si le profil existe et est actif, false sinon.
     */
    boolean isActive(Long profileId);

    /**
     * Récupère les informations d'un advertiser par son identifiant.
     *
     * @param advertiserId L'identifiant de l'advertiser.
     * @return Un Optional contenant le DTO de l'advertiser si trouvé.
     */
    Optional<AdvertiserDto> getAdvertiser(Long advertiserId);
}
