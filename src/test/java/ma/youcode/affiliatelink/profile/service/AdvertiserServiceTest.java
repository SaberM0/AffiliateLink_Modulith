package ma.youcode.affiliatelink.profile.service;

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
class AdvertiserServiceTest {

    @Mock
    private AdvertiserRepository advertiserRepository;

    @Mock
    private ProfileRepository profileRepository;

    private final AdvertiserMapper advertiserMapper = Mappers.getMapper(AdvertiserMapper.class);

    private AdvertiserService advertiserService;

    @BeforeEach
    void setUp() {
        advertiserService = new AdvertiserServiceImpl(advertiserRepository, profileRepository, advertiserMapper);
    }

    @Test
    @DisplayName("Création Advertiser : succès lorsque l'email est unique")
    void createAdvertiser_Success() {
        CreateAdvertiserRequest request = new CreateAdvertiserRequest(
                "contact@brand.com",
                "Nike Corp",
                "Equipement sportif",
                "https://www.nike.com"
        );

        when(profileRepository.existsByEmail("contact@brand.com")).thenReturn(false);
        when(advertiserRepository.save(any(Advertiser.class))).thenAnswer(invocation -> {
            Advertiser saved = invocation.getArgument(0);
            saved.setId(20L);
            saved.setCreatedAt(Instant.now());
            return saved;
        });

        AdvertiserResponse response = advertiserService.createAdvertiser(request);

        assertNotNull(response);
        assertEquals(20L, response.id());
        assertEquals("contact@brand.com", response.email());
        assertEquals(ProfileStatus.PENDING, response.status());
        assertEquals("Nike Corp", response.companyName());

        verify(profileRepository).existsByEmail("contact@brand.com");
        verify(advertiserRepository).save(any(Advertiser.class));
    }

    @Test
    @DisplayName("Création Advertiser : échec (409 Conflict) si l'email existe déjà")
    void createAdvertiser_DuplicateEmail_ShouldThrowException() {
        CreateAdvertiserRequest request = new CreateAdvertiserRequest(
                "existing@brand.com",
                "Adidas",
                "Sport",
                "https://www.adidas.com"
        );

        when(profileRepository.existsByEmail("existing@brand.com")).thenReturn(true);

        assertThrows(EmailAlreadyExistsException.class, () ->
                advertiserService.createAdvertiser(request)
        );
    }

    @Test
    @DisplayName("Consultation par ID existant : retourne le DTO correspondant")
    void getAdvertiserById_Found() {
        Advertiser advertiser = new Advertiser("puma@brand.com", "Puma", "Sport", "https://puma.com");
        advertiser.setId(2L);

        when(advertiserRepository.findById(2L)).thenReturn(Optional.of(advertiser));

        AdvertiserResponse response = advertiserService.getAdvertiserById(2L);

        assertNotNull(response);
        assertEquals(2L, response.id());
        assertEquals("puma@brand.com", response.email());
        assertEquals("Puma", response.companyName());
    }

    @Test
    @DisplayName("Consultation par ID inexistant : lève ResourceNotFoundException")
    void getAdvertiserById_NotFound() {
        when(advertiserRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                advertiserService.getAdvertiserById(999L)
        );
    }

    @Test
    @DisplayName("Consultation de la liste : retourne tous les advertisers")
    void getAllAdvertisers_Success() {
        Advertiser a1 = new Advertiser("a1@brand.com", "Corp1", "Tech", "https://corp1.com");
        a1.setId(1L);
        Advertiser a2 = new Advertiser("a2@brand.com", "Corp2", "Mode", "https://corp2.com");
        a2.setId(2L);

        when(advertiserRepository.findAll()).thenReturn(List.of(a1, a2));

        List<AdvertiserResponse> list = advertiserService.getAllAdvertisers();

        assertEquals(2, list.size());
        assertEquals("a1@brand.com", list.get(0).email());
        assertEquals("a2@brand.com", list.get(1).email());
    }
}
