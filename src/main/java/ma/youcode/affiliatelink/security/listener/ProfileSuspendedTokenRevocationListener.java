package ma.youcode.affiliatelink.security.listener;

import ma.youcode.affiliatelink.profile.ProfileSuspended;
import ma.youcode.affiliatelink.security.service.RefreshTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Révoque automatiquement tous les refresh tokens d'un utilisateur lorsqu'il est suspendu.
 */
@Component
public class ProfileSuspendedTokenRevocationListener {

    private static final Logger log = LoggerFactory.getLogger(ProfileSuspendedTokenRevocationListener.class);

    private final RefreshTokenService refreshTokenService;

    public ProfileSuspendedTokenRevocationListener(RefreshTokenService refreshTokenService) {
        this.refreshTokenService = refreshTokenService;
    }

    @ApplicationModuleListener
    public void onProfileSuspended(ProfileSuspended event) {
        log.info("Événement ProfileSuspended reçu dans le module security pour le profil ID : {}", event.profileId());
        refreshTokenService.revokeAllForProfile(event.profileId());
    }
}
