package ma.youcode.affiliatelink.profile;

/**
 * Événement publié par le module profile quand un compte passe au statut SUSPENDED.
 * Permet aux autres modules (notamment le module offer) de réagir de manière asynchrone et découplée.
 *
 * @param profileId L'identifiant du profil qui vient d'être suspendu.
 */
public record ProfileSuspended(Long profileId) {}
