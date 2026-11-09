package ma.youcode.affiliatelink.profile;

import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.repository.AdvertiserRepository;
import ma.youcode.affiliatelink.profile.repository.ProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Implémentation de l'API publique du module profile.
 * Package-private : accessible uniquement à l'intérieur du module profile.
 */
@Service
@Transactional(readOnly = true)
class ProfileApiImpl implements ProfileApi {

    private static final Logger log = LoggerFactory.getLogger(ProfileApiImpl.class);

    private final ProfileRepository profileRepository;
    private final AdvertiserRepository advertiserRepository;

    ProfileApiImpl(ProfileRepository profileRepository, AdvertiserRepository advertiserRepository) {
        this.profileRepository = profileRepository;
        this.advertiserRepository = advertiserRepository;
    }

    @Override
    public boolean isActive(Long profileId) {
        log.debug("Vérification si le profil {} est actif", profileId);
        return profileRepository.findById(profileId)
                .map(p -> p.getStatus() == ProfileStatus.ACTIVE)
                .orElse(false);
    }

    @Override
    public Optional<AdvertiserDto> getAdvertiser(Long advertiserId) {
        log.debug("Récupération de l'advertiser {}", advertiserId);
        return advertiserRepository.findById(advertiserId)
                .map(adv -> new AdvertiserDto(
                        adv.getId(),
                        adv.getEmail(),
                        adv.getCompanyName(),
                        adv.getSector(),
                        adv.getWebsite(),
                        adv.getStatus() == ProfileStatus.ACTIVE
                ));
    }
}
