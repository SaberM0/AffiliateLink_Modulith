package ma.youcode.affiliatelink.profile.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.ProfileSuspended;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.Profile;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.repository.ProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implémentation du service d'administration des profils.
 * 
 * Exigence stricte du brief :
 * - Les règles métier (transitions de statut) sont portées par les entités, pas par les contrôleurs.
 * - Quand un compte passe au statut SUSPENDED, le module profile publie un événement ProfileSuspended(profileId).
 */
@Service
@Transactional
public class AdminProfileServiceImpl implements AdminProfileService {

    private static final Logger log = LoggerFactory.getLogger(AdminProfileServiceImpl.class);

    private final ProfileRepository profileRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final EntityManager entityManager;

    public AdminProfileServiceImpl(ProfileRepository profileRepository,
                                   ApplicationEventPublisher eventPublisher,
                                   EntityManager entityManager) {
        this.profileRepository = profileRepository;
        this.eventPublisher = eventPublisher;
        this.entityManager = entityManager;
    }

    @Override
    public void updateProfileStatus(Long id, UpdateProfileStatusRequest request) {
        Profile profile = profileRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Profil", id));
        entityManager.refresh(profile, LockModeType.PESSIMISTIC_WRITE);

        ProfileStatus previousStatus = profile.getStatus();
        ProfileStatus targetStatus = request.status();

        if (previousStatus == targetStatus) {
            return;
        }

        log.info("Changement de statut pour le profil {} : {} -> {}", id, previousStatus, targetStatus);

        // Délégation de la transition à l'entité (règle métier)
        profile.changeStatus(targetStatus);
        profileRepository.save(profile);

        // Événement Spring Modulith : quand un compte passe au statut SUSPENDED
        if (targetStatus == ProfileStatus.SUSPENDED) {
            log.info("Publication de l'événement ProfileSuspended pour le profil {}", id);
            eventPublisher.publishEvent(new ProfileSuspended(id));
        }
    }
}
