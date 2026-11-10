package ma.youcode.affiliatelink.offer.listener;

import ma.youcode.affiliatelink.offer.service.CampaignService;
import ma.youcode.affiliatelink.profile.ProfileSuspended;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Listener Spring Modulith écoutant l'événement ProfileSuspended.
 *
 * Caractéristiques garanties par @ApplicationModuleListener :
 * - Déclenché de façon asynchrone après le commit de la transaction émettrice.
 * - S'exécute dans sa propre transaction indépendante.
 * - Enregistré dans le registre persistant JPA (spring-modulith-starter-jpa) pour garantir qu'aucun événement ne soit perdu.
 */
@Component
public class ProfileSuspendedListener {

    private static final Logger log = LoggerFactory.getLogger(ProfileSuspendedListener.class);

    private final CampaignService campaignService;

    public ProfileSuspendedListener(CampaignService campaignService) {
        this.campaignService = campaignService;
    }

    @ApplicationModuleListener
    public void onProfileSuspended(ProfileSuspended event) {
        log.info("Événement ProfileSuspended reçu pour le profil ID : {}. Déclenchement de la mise en pause des campagnes.",
                event.profileId());

        campaignService.pauseActiveCampaignsForAdvertiser(event.profileId());
    }
}
