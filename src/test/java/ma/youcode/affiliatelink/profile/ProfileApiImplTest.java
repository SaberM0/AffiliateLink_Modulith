package ma.youcode.affiliatelink.profile;

import jakarta.persistence.EntityManager;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.EmailAlreadyExistsException;
import ma.youcode.affiliatelink.profile.entity.Advertiser;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.entity.Publisher;
import ma.youcode.affiliatelink.profile.repository.AdminRepository;
import ma.youcode.affiliatelink.profile.repository.AdvertiserRepository;
import ma.youcode.affiliatelink.profile.repository.ProfileRepository;
import ma.youcode.affiliatelink.profile.repository.PublisherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileApiImplTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private AdvertiserRepository advertiserRepository;

    @Mock
    private PublisherRepository publisherRepository;

    @Mock
    private AdminRepository adminRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EntityManager entityManager;

    private ProfileApi profileApi;

    @BeforeEach
    void setUp() {
        profileApi = new ProfileApiImpl(
                profileRepository, advertiserRepository, publisherRepository, adminRepository, passwordEncoder,
                entityManager
        );
    }

    @Test
    @DisplayName("isActive retourne true uniquement si le profil existe et est ACTIVE")
    void shouldReturnTrueWhenProfileExistsAndIsActive() {
        // Given
        Advertiser active = new Advertiser("active@brand.com", "hash", "Brand", "Tech", "https://brand.com");
        active.setId(1L);
        active.changeStatus(ProfileStatus.ACTIVE);
        when(profileRepository.findById(1L)).thenReturn(Optional.of(active));
        when(profileRepository.findById(2L)).thenReturn(Optional.empty());

        // When / Then
        assertThat(profileApi.isActive(1L)).isTrue();
        assertThat(profileApi.isActive(2L)).isFalse();
    }

    @Test
    @DisplayName("Le verrou d'advertiser retourne son état actif et refuse les autres profils")
    void shouldLockAdvertiserAndReturnItsCurrentStatus() {
        Advertiser advertiser = new Advertiser("lock@brand.com", "hash", "Brand", "Tech", "https://brand.com");
        advertiser.setId(3L);
        advertiser.changeStatus(ProfileStatus.ACTIVE);
        Publisher publisher = new Publisher("publisher@test.com", "John", "Doe", Niche.TECH, "Bio", "FR");
        publisher.setId(4L);
        when(profileRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(advertiser));
        when(profileRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(publisher));
        when(profileRepository.findByIdForUpdate(5L)).thenReturn(Optional.empty());

        assertThat(profileApi.lockAdvertiserAndIsActive(3L)).isTrue();
        assertThat(profileApi.lockAdvertiserAndIsActive(4L)).isFalse();
        assertThat(profileApi.lockAdvertiserAndIsActive(5L)).isFalse();
        verify(entityManager).refresh(advertiser, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
    }

    @Test
    @DisplayName("getAdvertiser retourne le DTO public si l'advertiser existe")
    void shouldReturnAdvertiserDtoWhenFound() {
        // Given
        Advertiser advertiser = new Advertiser("adv@brand.com", "hash", "Corp", "Finance", "https://corp.com");
        advertiser.setId(10L);
        advertiser.changeStatus(ProfileStatus.ACTIVE);
        when(advertiserRepository.findById(10L)).thenReturn(Optional.of(advertiser));

        // When
        Optional<AdvertiserDto> result = profileApi.getAdvertiser(10L);

        // Then
        assertThat(result).isPresent();
        assertThat(result.get().companyName()).isEqualTo("Corp");
        assertThat(result.get().active()).isTrue();
    }

    @Test
    @DisplayName("registerPublisher hache le mot de passe et crée un profil PENDING")
    void shouldRegisterPublisherWithHashedPassword() {
        // Given
        RegisterPublisherCommand cmd = new RegisterPublisherCommand(
                "pub@test.com", "Secret123!", "Sara", "Ali", Niche.TECH, "Bio", "Maroc"
        );
        when(profileRepository.existsByEmail("pub@test.com")).thenReturn(false);
        when(passwordEncoder.encode("Secret123!")).thenReturn("encoded-bcrypt");
        when(publisherRepository.save(any(Publisher.class))).thenAnswer(inv -> {
            Publisher p = inv.getArgument(0);
            p.setId(5L);
            return p;
        });

        // When
        PublisherDto result = profileApi.registerPublisher(cmd);

        // Then
        assertThat(result.id()).isEqualTo(5L);
        assertThat(result.status()).isEqualTo("PENDING");
        assertThat(result.role()).isEqualTo(Role.PUBLISHER);
        verify(passwordEncoder).encode("Secret123!");
    }

    @Test
    @DisplayName("registerAdvertiser refuse un email déjà utilisé")
    void shouldRejectDuplicateEmailOnRegisterAdvertiser() {
        // Given
        RegisterAdvertiserCommand cmd = new RegisterAdvertiserCommand(
                "dup@brand.com", "Secret123!", "Corp", "Tech", "https://corp.com"
        );
        when(profileRepository.existsByEmail("dup@brand.com")).thenReturn(true);

        // When / Then
        assertThatThrownBy(() -> profileApi.registerAdvertiser(cmd))
                .isInstanceOf(EmailAlreadyExistsException.class);
        verify(advertiserRepository, never()).save(any());
    }
}
