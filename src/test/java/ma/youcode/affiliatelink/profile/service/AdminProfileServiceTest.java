package ma.youcode.affiliatelink.profile.service;

import jakarta.persistence.EntityManager;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminProfileServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private EntityManager entityManager;

    private AdminProfileService adminProfileService;

    @BeforeEach
    void setUp() {
        adminProfileService = new AdminProfileServiceImpl(profileRepository, eventPublisher, entityManager);
    }

    @Test
    @DisplayName("L'activation d'un compte ne publie aucun événement ProfileSuspended")
    void shouldNotPublishEventWhenProfileIsActivated() {
        Profile profile = new Publisher("user@test.com", "John", "Doe", Niche.TECH, "Bio", "FR");
        profile.setId(1L);
        when(profileRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenReturn(profile);

        adminProfileService.updateProfileStatus(1L, new UpdateProfileStatusRequest(ProfileStatus.ACTIVE));

        assertThat(profile.getStatus()).isEqualTo(ProfileStatus.ACTIVE);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("La suspension d'un compte publie l'événement ProfileSuspended")
    void shouldPublishProfileSuspendedWhenAccountIsSuspended() {
        Profile profile = new Publisher("user@test.com", "John", "Doe", Niche.TECH, "Bio", "FR");
        profile.setId(1L);
        profile.changeStatus(ProfileStatus.ACTIVE);
        when(profileRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenReturn(profile);

        adminProfileService.updateProfileStatus(1L, new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED));

        assertThat(profile.getStatus()).isEqualTo(ProfileStatus.SUSPENDED);
        verify(eventPublisher).publishEvent(new ProfileSuspended(1L));
        org.mockito.Mockito.verify(entityManager)
                .refresh(profile, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
    }

    @Test
    @DisplayName("Une demande répétée vers le statut courant ne republie aucun événement")
    void shouldIgnoreRepeatedStatusWithoutPublishingAnotherEvent() {
        Profile profile = new Publisher("user@test.com", "John", "Doe", Niche.TECH, "Bio", "FR");
        profile.setId(1L);
        profile.changeStatus(ProfileStatus.ACTIVE);
        when(profileRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(profile));

        adminProfileService.updateProfileStatus(
                1L, new UpdateProfileStatusRequest(ProfileStatus.ACTIVE)
        );

        verify(profileRepository, never()).save(any(Profile.class));
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void shouldRejectIllegalStatusTransition() {
        Profile profile = new Publisher("user@test.com", "John", "Doe", Niche.TECH, "Bio", "FR");
        profile.setId(1L);
        when(profileRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(profile));

        assertThatThrownBy(() -> adminProfileService.updateProfileStatus(
                1L, new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED)
        )).isInstanceOf(IllegalStatusTransitionException.class);

        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Un profil inexistant lève une ResourceNotFoundException")
    void shouldFailWhenProfileDoesNotExist() {
        when(profileRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminProfileService.updateProfileStatus(
                999L, new UpdateProfileStatusRequest(ProfileStatus.ACTIVE)
        )).isInstanceOf(ResourceNotFoundException.class);
    }
}
