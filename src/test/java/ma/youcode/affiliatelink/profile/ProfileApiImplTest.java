package ma.youcode.affiliatelink.profile;

import ma.youcode.affiliatelink.profile.entity.Advertiser;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.repository.AdvertiserRepository;
import ma.youcode.affiliatelink.profile.repository.ProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileApiImplTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private AdvertiserRepository advertiserRepository;

    private ProfileApi profileApi;

    @BeforeEach
    void setUp() {
        profileApi = new ProfileApiImpl(profileRepository, advertiserRepository);
    }

    @Test
    @DisplayName("isActive retourne true uniquement si le profil existe et est ACTIVE")
    void shouldReturnTrueWhenProfileExistsAndIsActive() {
        // Given
        Advertiser active = new Advertiser("active@brand.com", "Brand", "Tech", "https://brand.com");
        active.setId(1L);
        active.changeStatus(ProfileStatus.ACTIVE);
        when(profileRepository.findById(1L)).thenReturn(Optional.of(active));
        when(profileRepository.findById(2L)).thenReturn(Optional.empty());

        // When / Then
        assertThat(profileApi.isActive(1L)).isTrue();
        assertThat(profileApi.isActive(2L)).isFalse();
    }

    @Test
    @DisplayName("getAdvertiser retourne le DTO public si l'advertiser existe")
    void shouldReturnAdvertiserDtoWhenFound() {
        // Given
        Advertiser advertiser = new Advertiser("adv@brand.com", "Corp", "Finance", "https://corp.com");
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
}
