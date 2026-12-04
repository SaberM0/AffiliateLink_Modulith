package ma.youcode.affiliatelink.profile.service;

import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.EmailAlreadyExistsException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.dto.request.CreateAdvertiserRequest;
import ma.youcode.affiliatelink.profile.dto.response.AdvertiserResponse;
import ma.youcode.affiliatelink.profile.entity.Advertiser;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.mapper.AdvertiserMapper;
import ma.youcode.affiliatelink.profile.repository.AdvertiserRepository;
import ma.youcode.affiliatelink.profile.repository.ProfileRepository;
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
class AdvertiserServiceTest {

    @Mock
    private AdvertiserRepository advertiserRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private final AdvertiserMapper advertiserMapper = Mappers.getMapper(AdvertiserMapper.class);

    private AdvertiserService advertiserService;

    @BeforeEach
    void setUp() {
        advertiserService = new AdvertiserServiceImpl(
                advertiserRepository, profileRepository, advertiserMapper, passwordEncoder
        );
    }

    @Test
    @DisplayName("Un advertiser créé a le statut PENDING et un mot de passe haché")
    void shouldCreateAdvertiserWithPendingStatus() {
        // Given
        CreateAdvertiserRequest request = new CreateAdvertiserRequest(
                "contact@brand.com", "Secret123!", "Nike Corp", "Equipement sportif", "https://www.nike.com"
        );
        when(profileRepository.existsByEmail("contact@brand.com")).thenReturn(false);
        when(passwordEncoder.encode("Secret123!")).thenReturn("hashed-pw");
        when(advertiserRepository.save(any(Advertiser.class))).thenAnswer(invocation -> {
            Advertiser saved = invocation.getArgument(0);
            saved.setId(20L);
            saved.setCreatedAt(Instant.now());
            assertThat(saved.getPassword()).isEqualTo("hashed-pw");
            assertThat(saved.getRole()).isEqualTo(Role.ADVERTISER);
            return saved;
        });

        // When
        AdvertiserResponse response = advertiserService.createAdvertiser(request);

        // Then
        assertThat(response.status()).isEqualTo(ProfileStatus.PENDING);
        assertThat(response.email()).isEqualTo("contact@brand.com");
        verify(passwordEncoder).encode("Secret123!");
        verify(advertiserRepository).save(any(Advertiser.class));
    }

    @Test
    @DisplayName("Un email déjà utilisé est refusé et aucun profil n'est créé")
    void shouldRejectDuplicateEmailWithoutCreatingProfile() {
        // Given
        CreateAdvertiserRequest request = new CreateAdvertiserRequest(
                "existing@brand.com", "Secret123!", "Adidas", "Sport", "https://www.adidas.com"
        );
        when(profileRepository.existsByEmail("existing@brand.com")).thenReturn(true);

        // When / Then
        assertThatThrownBy(() -> advertiserService.createAdvertiser(request))
                .isInstanceOf(EmailAlreadyExistsException.class);
        verify(advertiserRepository, never()).save(any());
    }

    @Test
    void shouldReturnAdvertiserWhenIdExists() {
        Advertiser advertiser = new Advertiser("puma@brand.com", "hash", "Puma", "Sport", "https://puma.com");
        advertiser.setId(2L);
        when(advertiserRepository.findById(2L)).thenReturn(Optional.of(advertiser));

        AdvertiserResponse response = advertiserService.getAdvertiserById(2L);

        assertThat(response.id()).isEqualTo(2L);
        assertThat(response.companyName()).isEqualTo("Puma");
    }

    @Test
    void shouldFailWhenAdvertiserDoesNotExist() {
        when(advertiserRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> advertiserService.getAdvertiserById(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");
    }

    @Test
    void shouldReturnAllAdvertisers() {
        Advertiser a1 = new Advertiser("a1@brand.com", "hash", "Corp1", "Tech", "https://corp1.com");
        a1.setId(1L);
        Advertiser a2 = new Advertiser("a2@brand.com", "hash", "Corp2", "Mode", "https://corp2.com");
        a2.setId(2L);
        when(advertiserRepository.findAll()).thenReturn(List.of(a1, a2));

        assertThat(advertiserService.getAllAdvertisers())
                .extracting(AdvertiserResponse::email)
                .containsExactly("a1@brand.com", "a2@brand.com");
    }
}
