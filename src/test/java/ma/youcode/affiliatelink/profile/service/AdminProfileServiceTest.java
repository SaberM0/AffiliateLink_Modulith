package ma.youcode.affiliatelink.profile.service;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.ProfileSuspended;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.Profile;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.entity.Publisher;
import ma.youcode.affiliatelink.profile.repository.ProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminProfileServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private AdminProfileService adminProfileService;

    @BeforeEach
    void setUp() {
        adminProfileService = new AdminProfileServiceImpl(profileRepository, eventPublisher);
    }

    @Test
    @DisplayName("Validation admin : passage réussi de PENDING à ACTIVE")
    void updateProfileStatus_PendingToActive_Success() {
        Profile profile = new Publisher("user@test.com", "John", "Doe", Niche.TECH, "Bio", "FR");
        profile.setId(1L);

        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenReturn(profile);

        UpdateProfileStatusRequest request = new UpdateProfileStatusRequest(ProfileStatus.ACTIVE);
        adminProfileService.updateProfileStatus(1L, request);

        assertEquals(ProfileStatus.ACTIVE, profile.getStatus());
        verify(profileRepository).save(profile);
    }

    @Test
    @DisplayName("Suspension admin : passage de ACTIVE à SUSPENDED et publication de l'événement ProfileSuspended")
    void updateProfileStatus_ActiveToSuspended_SuccessAndPublishEvent() {
        Profile profile = new Publisher("user@test.com", "John", "Doe", Niche.TECH, "Bio", "FR");
        profile.setId(1L);
        profile.changeStatus(ProfileStatus.ACTIVE);

        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenReturn(profile);

        UpdateProfileStatusRequest request = new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED);
        adminProfileService.updateProfileStatus(1L, request);

        assertEquals(ProfileStatus.SUSPENDED, profile.getStatus());
        verify(profileRepository).save(profile);
        verify(eventPublisher).publishEvent(new ProfileSuspended(1L));
    }

    @Test
    @DisplayName("Transition illégale : PENDING vers SUSPENDED lève IllegalStatusTransitionException")
    void updateProfileStatus_IllegalTransition_ShouldThrowException() {
        Profile profile = new Publisher("user@test.com", "John", "Doe", Niche.TECH, "Bio", "FR");
        profile.setId(1L);

        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));

        UpdateProfileStatusRequest request = new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED);

        assertThrows(IllegalStatusTransitionException.class, () ->
                adminProfileService.updateProfileStatus(1L, request)
        );
    }

    @Test
    @DisplayName("Profil inexistant : lève ResourceNotFoundException")
    void updateProfileStatus_NotFound_ShouldThrowException() {
        when(profileRepository.findById(999L)).thenReturn(Optional.empty());

        UpdateProfileStatusRequest request = new UpdateProfileStatusRequest(ProfileStatus.ACTIVE);

        assertThrows(ResourceNotFoundException.class, () ->
                adminProfileService.updateProfileStatus(999L, request)
        );
    }
}
