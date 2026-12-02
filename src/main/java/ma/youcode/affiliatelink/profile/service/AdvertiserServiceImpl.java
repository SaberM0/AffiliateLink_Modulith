package ma.youcode.affiliatelink.profile.service;

import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.EmailAlreadyExistsException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.dto.request.CreateAdvertiserRequest;
import ma.youcode.affiliatelink.profile.dto.response.AdvertiserResponse;
import ma.youcode.affiliatelink.profile.entity.Advertiser;
import ma.youcode.affiliatelink.profile.mapper.AdvertiserMapper;
import ma.youcode.affiliatelink.profile.repository.AdvertiserRepository;
import ma.youcode.affiliatelink.profile.repository.ProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class AdvertiserServiceImpl implements AdvertiserService {

    private static final Logger log = LoggerFactory.getLogger(AdvertiserServiceImpl.class);

    private final AdvertiserRepository advertiserRepository;
    private final ProfileRepository profileRepository;
    private final AdvertiserMapper advertiserMapper;
    private final PasswordEncoder passwordEncoder;

    public AdvertiserServiceImpl(AdvertiserRepository advertiserRepository,
                                 ProfileRepository profileRepository,
                                 AdvertiserMapper advertiserMapper,
                                 PasswordEncoder passwordEncoder) {
        this.advertiserRepository = advertiserRepository;
        this.profileRepository = profileRepository;
        this.advertiserMapper = advertiserMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public AdvertiserResponse createAdvertiser(CreateAdvertiserRequest request) {
        log.info("Création d'un nouvel advertiser");

        if (profileRepository.existsByEmail(request.email())) {
            log.warn("Tentative de création d'advertiser refusée : email déjà utilisé");
            throw new EmailAlreadyExistsException();
        }

        Advertiser advertiser = advertiserMapper.toEntity(request);
        advertiser.setPassword(passwordEncoder.encode(request.password()));
        advertiser.setRole(Role.ADVERTISER);
        Advertiser savedAdvertiser = advertiserRepository.save(advertiser);

        log.info("Advertiser créé avec succès, identifiant : {}", savedAdvertiser.getId());
        return advertiserMapper.toResponse(savedAdvertiser);
    }

    @Override
    @Transactional(readOnly = true)
    public AdvertiserResponse getAdvertiserById(Long id) {
        log.debug("Recherche de l'advertiser par ID : {}", id);
        Advertiser advertiser = advertiserRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Advertiser", id));
        return advertiserMapper.toResponse(advertiser);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdvertiserResponse> getAllAdvertisers() {
        log.debug("Récupération de tous les advertisers");
        return advertiserMapper.toResponseList(advertiserRepository.findAll());
    }
}
