package ma.youcode.affiliatelink.profile.service;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.Role;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublisherServiceTest {

    @Mock
    private PublisherRepository publisherRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private final PublisherMapper publisherMapper = Mappers.getMapper(PublisherMapper.class);

    private PublisherService publisherService;

    @BeforeEach
    void setUp() {
        publisherService = new PublisherServiceImpl(
                publisherRepository, profileRepository, publisherMapper, passwordEncoder
        );
    }

    @Test
    @DisplayName("Un publisher créé a le statut PENDING et un mot de passe haché")
    void shouldCreatePublisherWithPendingStatus() {
        // Given
        CreatePublisherRequest request = new CreatePublisherRequest(
                "creator@youtube.com", "Secret123!", "Thomas", "Dubois", Niche.TECH, "Tech reviewer", "France"
        );
        when(profileRepository.existsByEmail("creator@youtube.com")).thenReturn(false);
        when(passwordEncoder.encode("Secret123!")).thenReturn("hashed-pw");
        when(publisherRepository.save(any(Publisher.class))).thenAnswer(invocation -> {
            Publisher saved = invocation.getArgument(0);
            saved.setId(10L);
            saved.setCreatedAt(Instant.now());
            assertThat(saved.getPassword()).isEqualTo("hashed-pw");
            assertThat(saved.getRole()).isEqualTo(Role.PUBLISHER);
            return saved;
        });

        // When
        PublisherResponse response = publisherService.createPublisher(request);

        // Then
        assertThat(response.status()).isEqualTo(ProfileStatus.PENDING);
        assertThat(response.email()).isEqualTo("creator@youtube.com");
        verify(passwordEncoder).encode("Secret123!");
        verify(publisherRepository).save(any(Publisher.class));
    }

    @Test
    @DisplayName("Un email déjà utilisé est refusé et aucun profil n'est créé")
    void shouldRejectDuplicateEmailWithoutCreatingProfile() {
        // Given
        CreatePublisherRequest request = new CreatePublisherRequest(
                "existing@example.com", "Secret123!", "Jean", "Dupont", Niche.GAMING, "Gaming streamer", "Belgique"
        );
        when(profileRepository.existsByEmail("existing@example.com")).thenReturn(true);

        // When / Then
        assertThatThrownBy(() -> publisherService.createPublisher(request))
                .isInstanceOf(EmailAlreadyExistsException.class);
        verify(publisherRepository, never()).save(any());
    }

    @Test
    void shouldReturnPublisherWhenIdExists() {
        Publisher publisher = new Publisher("found@example.com", "hash", "Lucie", "Bernard", Niche.LIFESTYLE, "Bio", "Suisse");
        publisher.setId(1L);
        when(publisherRepository.findById(1L)).thenReturn(Optional.of(publisher));

        PublisherResponse response = publisherService.getPublisherById(1L);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.firstName()).isEqualTo("Lucie");
    }

    @Test
    void shouldFailWhenPublisherDoesNotExist() {
        when(publisherRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> publisherService.getPublisherById(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldReturnAllPublishers() {
        Publisher p1 = new Publisher("p1@example.com", "hash", "A", "B", Niche.FOOD, "Bio", "France");
        p1.setId(1L);
        Publisher p2 = new Publisher("p2@example.com", "hash", "C", "D", Niche.SPORT, "Bio", "Canada");
        p2.setId(2L);
        when(publisherRepository.findAll()).thenReturn(List.of(p1, p2));

        assertThat(publisherService.getAllPublishers()).hasSize(2);
    }
}
