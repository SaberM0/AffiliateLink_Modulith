package ma.youcode.affiliatelink.profile;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import ma.youcode.affiliatelink.common.exception.EmailAlreadyExistsException;
import ma.youcode.affiliatelink.profile.entity.Admin;
import ma.youcode.affiliatelink.profile.entity.Advertiser;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.entity.Publisher;
import ma.youcode.affiliatelink.profile.repository.AdminRepository;
import ma.youcode.affiliatelink.profile.repository.AdvertiserRepository;
import ma.youcode.affiliatelink.profile.repository.ProfileRepository;
import ma.youcode.affiliatelink.profile.repository.PublisherRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Implémentation de l'API publique du module profile.
 * Package-private : accessible uniquement via l'interface ProfileApi.
 */
@Service
@Transactional(readOnly = true)
class ProfileApiImpl implements ProfileApi {

    private static final Logger log = LoggerFactory.getLogger(ProfileApiImpl.class);

    private final ProfileRepository profileRepository;
    private final AdvertiserRepository advertiserRepository;
    private final PublisherRepository publisherRepository;
    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final EntityManager entityManager;

    ProfileApiImpl(ProfileRepository profileRepository,
                   AdvertiserRepository advertiserRepository,
                   PublisherRepository publisherRepository,
                   AdminRepository adminRepository,
                   PasswordEncoder passwordEncoder,
                   EntityManager entityManager) {
        this.profileRepository = profileRepository;
        this.advertiserRepository = advertiserRepository;
        this.publisherRepository = publisherRepository;
        this.adminRepository = adminRepository;
        this.passwordEncoder = passwordEncoder;
        this.entityManager = entityManager;
    }

    @Override
    public boolean isActive(Long profileId) {
        log.debug("Vérification du statut actif pour le profil ID : {}", profileId);
        return profileRepository.findById(profileId)
                .map(p -> p.getStatus() == ProfileStatus.ACTIVE)
                .orElse(false);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = false)
    public boolean lockAdvertiserAndIsActive(Long advertiserId) {
        return profileRepository.findByIdForUpdate(advertiserId)
                .map(profile -> {
                    entityManager.refresh(profile, LockModeType.PESSIMISTIC_WRITE);
                    return profile instanceof Advertiser && profile.getStatus() == ProfileStatus.ACTIVE;
                })
                .orElse(false);
    }

    @Override
    public Optional<AdvertiserDto> getAdvertiser(Long advertiserId) {
        log.debug("Récupération de l'advertiser ID : {}", advertiserId);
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

    @Override
    public Optional<AuthProfileDto> findAuthProfileByEmail(String email) {
        log.debug("Recherche des informations d'authentification pour un profil");
        return profileRepository.findByEmail(email)
                .map(p -> new AuthProfileDto(
                        p.getId(),
                        p.getEmail(),
                        p.getPassword(),
                        p.getRole(),
                        p.getStatus() == ProfileStatus.ACTIVE
                ));
    }

    @Override
    public Optional<AuthProfileDto> findAuthProfileById(Long profileId) {
        log.debug("Recherche des informations d'authentification pour le profil ID : {}", profileId);
        return profileRepository.findById(profileId)
                .map(p -> new AuthProfileDto(
                        p.getId(),
                        p.getEmail(),
                        p.getPassword(),
                        p.getRole(),
                        p.getStatus() == ProfileStatus.ACTIVE
                ));
    }

    @Override
    @Transactional
    public PublisherDto registerPublisher(RegisterPublisherCommand command) {
        log.info("Inscription d'un nouveau publisher");
        if (profileRepository.existsByEmail(command.email())) {
            log.warn("Tentative d'inscription publisher refusée : email déjà utilisé");
            throw new EmailAlreadyExistsException();
        }

        String encodedPassword = passwordEncoder.encode(command.rawPassword());
        Publisher publisher = new Publisher(
                command.email(),
                encodedPassword,
                command.firstName(),
                command.lastName(),
                command.niche(),
                command.bio(),
                command.country()
        );
        Publisher saved = publisherRepository.save(publisher);
        log.info("Publisher inscrit avec succès, identifiant : {}", saved.getId());

        return new PublisherDto(
                saved.getId(),
                saved.getEmail(),
                saved.getStatus().name(),
                saved.getRole(),
                saved.getCreatedAt(),
                saved.getFirstName(),
                saved.getLastName(),
                saved.getNiche(),
                saved.getBio(),
                saved.getCountry()
        );
    }

    @Override
    @Transactional
    public AdvertiserDto registerAdvertiser(RegisterAdvertiserCommand command) {
        log.info("Inscription d'un nouvel advertiser");
        if (profileRepository.existsByEmail(command.email())) {
            log.warn("Tentative d'inscription advertiser refusée : email déjà utilisé");
            throw new EmailAlreadyExistsException();
        }

        String encodedPassword = passwordEncoder.encode(command.rawPassword());
        Advertiser advertiser = new Advertiser(
                command.email(),
                encodedPassword,
                command.companyName(),
                command.sector(),
                command.website()
        );
        Advertiser saved = advertiserRepository.save(advertiser);
        log.info("Advertiser inscrit avec succès, identifiant : {}", saved.getId());

        return new AdvertiserDto(
                saved.getId(),
                saved.getEmail(),
                saved.getCompanyName(),
                saved.getSector(),
                saved.getWebsite(),
                saved.getStatus() == ProfileStatus.ACTIVE
        );
    }

    @Override
    @Transactional
    public void createAdminIfAbsent(String email, String encodedPassword) {
        if (profileRepository.existsByEmail(email)) {
            return;
        }
        Admin admin = new Admin(email, encodedPassword);
        Admin saved = adminRepository.save(admin);
        log.info("Compte administrateur initialisé, identifiant : {}", saved.getId());
    }
}
