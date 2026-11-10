package ma.youcode.affiliatelink.profile.service;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.exception.EmailAlreadyExistsException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.dto.request.CreatePublisherRequest;
import ma.youcode.affiliatelink.profile.dto.response.PublisherResponse;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.entity.Publisher;
import ma.youcode.affiliatelink.profile.mapper.PublisherMapper;
import ma.youcode.affiliatelink.profile.repository.ProfileRepository;
import ma.youcode.affiliatelink.profile.repository.PublisherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublisherServiceTest {

    @Mock
    private PublisherRepository publisherRepository;

    @Mock
    private ProfileRepository profileRepository;

    private final PublisherMapper publisherMapper = Mappers.getMapper(PublisherMapper.class);

    private PublisherService publisherService;

    @BeforeEach
    void setUp() {
        publisherService = new PublisherServiceImpl(publisherRepository, profileRepository, publisherMapper);
    }

    @Test
    @DisplayName("Création Publisher : succès lorsque l'email est unique")
    void createPublisher_Success() {
        CreatePublisherRequest request = new CreatePublisherRequest(
                "creator@youtube.com",
                "Thomas",
                "Dubois",
                Niche.TECH,
                "Tech reviewer",
                "France"
        );

        when(profileRepository.existsByEmail("creator@youtube.com")).thenReturn(false);
        when(publisherRepository.save(any(Publisher.class))).thenAnswer(invocation -> {
            Publisher saved = invocation.getArgument(0);
            saved.setId(10L);
            saved.setCreatedAt(Instant.now());
            return saved;
        });

        PublisherResponse response = publisherService.createPublisher(request);

        assertNotNull(response);
        assertEquals(10L, response.id());
        assertEquals("creator@youtube.com", response.email());
        assertEquals(ProfileStatus.PENDING, response.status());
        assertEquals("Thomas", response.firstName());
        assertEquals(Niche.TECH, response.niche());

        verify(profileRepository).existsByEmail("creator@youtube.com");
        verify(publisherRepository).save(any(Publisher.class));
    }

    @Test
    @DisplayName("Création Publisher : échec (409 Conflict) si l'email existe déjà")
    void createPublisher_DuplicateEmail_ShouldThrowException() {
        CreatePublisherRequest request = new CreatePublisherRequest(
                "existing@example.com",
                "Jean",
                "Dupont",
                Niche.GAMING,
                "Gaming streamer",
                "Belgique"
        );

        when(profileRepository.existsByEmail("existing@example.com")).thenReturn(true);

        assertThrows(EmailAlreadyExistsException.class, () ->
                publisherService.createPublisher(request)
        );
    }

    @Test
    @DisplayName("Consultation par ID existant : retourne le DTO correspondant")
    void getPublisherById_Found() {
        Publisher publisher = new Publisher("found@example.com", "Lucie", "Bernard", Niche.LIFESTYLE, "Bio", "Suisse");
        publisher.setId(1L);

        when(publisherRepository.findById(1L)).thenReturn(Optional.of(publisher));

        PublisherResponse response = publisherService.getPublisherById(1L);

        assertNotNull(response);
        assertEquals(1L, response.id());
        assertEquals("found@example.com", response.email());
        assertEquals("Lucie", response.firstName());
    }

    @Test
    @DisplayName("Consultation par ID inexistant : lève ResourceNotFoundException")
    void getPublisherById_NotFound() {
        when(publisherRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                publisherService.getPublisherById(999L)
        );
    }

    @Test
    @DisplayName("Consultation de la liste : retourne tous les publishers")
    void getAllPublishers_Success() {
        Publisher p1 = new Publisher("p1@example.com", "A", "B", Niche.FOOD, "Bio", "France");
        p1.setId(1L);
        Publisher p2 = new Publisher("p2@example.com", "C", "D", Niche.SPORT, "Bio", "Canada");
        p2.setId(2L);

        when(publisherRepository.findAll()).thenReturn(List.of(p1, p2));

        List<PublisherResponse> list = publisherService.getAllPublishers();

        assertEquals(2, list.size());
        assertEquals("p1@example.com", list.get(0).email());
        assertEquals("p2@example.com", list.get(1).email());
    }
}
