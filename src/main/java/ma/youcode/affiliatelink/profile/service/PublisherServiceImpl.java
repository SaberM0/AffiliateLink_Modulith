package ma.youcode.affiliatelink.profile.service;

import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.EmailAlreadyExistsException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.dto.request.CreatePublisherRequest;
import ma.youcode.affiliatelink.profile.dto.response.PublisherResponse;
import ma.youcode.affiliatelink.profile.entity.Publisher;
import ma.youcode.affiliatelink.profile.mapper.PublisherMapper;
import ma.youcode.affiliatelink.profile.repository.ProfileRepository;
import ma.youcode.affiliatelink.profile.repository.PublisherRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class PublisherServiceImpl implements PublisherService {

    private static final Logger log = LoggerFactory.getLogger(PublisherServiceImpl.class);

    private final PublisherRepository publisherRepository;
    private final ProfileRepository profileRepository;
    private final PublisherMapper publisherMapper;
    private final PasswordEncoder passwordEncoder;

    public PublisherServiceImpl(PublisherRepository publisherRepository,
                                ProfileRepository profileRepository,
                                PublisherMapper publisherMapper,
                                PasswordEncoder passwordEncoder) {
        this.publisherRepository = publisherRepository;
        this.profileRepository = profileRepository;
        this.publisherMapper = publisherMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public PublisherResponse createPublisher(CreatePublisherRequest request) {
        log.info("Création d'un nouveau publisher");

        if (profileRepository.existsByEmail(request.email())) {
            log.warn("Tentative de création de publisher refusée : email déjà utilisé");
            throw new EmailAlreadyExistsException();
        }

        Publisher publisher = publisherMapper.toEntity(request);
        publisher.setPassword(passwordEncoder.encode(request.password()));
        publisher.setRole(Role.PUBLISHER);
        Publisher savedPublisher = publisherRepository.save(publisher);

        log.info("Publisher créé avec succès, identifiant : {}", savedPublisher.getId());
        return publisherMapper.toResponse(savedPublisher);
    }

    @Override
    @Transactional(readOnly = true)
    public PublisherResponse getPublisherById(Long id) {
        log.debug("Recherche du publisher par ID : {}", id);
        Publisher publisher = publisherRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Publisher", id));
        return publisherMapper.toResponse(publisher);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublisherResponse> getAllPublishers() {
        log.debug("Récupération de tous les publishers");
        return publisherMapper.toResponseList(publisherRepository.findAll());
    }
}
