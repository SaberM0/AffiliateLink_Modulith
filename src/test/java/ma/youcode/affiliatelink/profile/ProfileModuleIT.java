package ma.youcode.affiliatelink.profile;

import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.Advertiser;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.repository.AdvertiserRepository;
import ma.youcode.affiliatelink.profile.service.AdminProfileService;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.PublishedEvents;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ApplicationModuleTest
class ProfileModuleIT extends PostgresContainerSupport {

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AdminProfileService adminProfileService;

    @Autowired
    private AdvertiserRepository advertiserRepository;

    @Test
    @DisplayName("La suspension publie ProfileSuspended ; l'activation n'en publie aucun")
    void shouldPublishProfileSuspendedOnlyOnSuspension(PublishedEvents events) {
        // Given
        Advertiser advertiser = new Advertiser(
                "module-" + UUID.randomUUID() + "@test.com",
                "Module Brand", "Tech", "https://module.com"
        );
        advertiser = advertiserRepository.save(advertiser);

        // When
        adminProfileService.updateProfileStatus(advertiser.getId(), new UpdateProfileStatusRequest(ProfileStatus.ACTIVE));

        // Then
        assertThat(events.ofType(ProfileSuspended.class)).isEmpty();

        // When
        adminProfileService.updateProfileStatus(advertiser.getId(), new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED));

        // Then
        assertThat(events.ofType(ProfileSuspended.class))
                .extracting(ProfileSuspended::profileId)
                .containsExactly(advertiser.getId());
    }
}
