package ma.youcode.affiliatelink.profile.entity;

import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProfileStatusTransitionTest {

    private static class TestProfile extends Profile {
        TestProfile(String email) {
            super(email, "hashed-pw", Role.PUBLISHER);
        }
    }

    @Test
    @DisplayName("Un profil créé a le statut PENDING")
    void shouldInitializeNewProfileWithPendingStatus() {
        // Given / When
        TestProfile profile = new TestProfile("test@domain.com");

        // Then
        assertThat(profile.getStatus()).isEqualTo(ProfileStatus.PENDING);
        assertThat(profile.getCreatedAt()).isNotNull();
    }

    @ParameterizedTest(name = "transition autorisée {0} -> {1}")
    @CsvSource({
            "PENDING, ACTIVE",
            "ACTIVE, SUSPENDED",
            "SUSPENDED, ACTIVE"
    })
    void shouldAllowLegalProfileStatusTransitions(ProfileStatus from, ProfileStatus to) {
        // Given
        TestProfile profile = profileInStatus(from);

        // When
        profile.changeStatus(to);

        // Then
        assertThat(profile.getStatus()).isEqualTo(to);
    }

    @ParameterizedTest(name = "transition interdite {0} -> {1}")
    @CsvSource({
            "PENDING, PENDING",
            "PENDING, SUSPENDED",
            "ACTIVE, ACTIVE",
            "ACTIVE, PENDING",
            "SUSPENDED, SUSPENDED",
            "SUSPENDED, PENDING"
    })
    void shouldRejectIllegalProfileStatusTransitions(ProfileStatus from, ProfileStatus to) {
        // Given
        TestProfile profile = profileInStatus(from);

        // When / Then
        assertThatThrownBy(() -> profile.changeStatus(to))
                .isInstanceOf(IllegalStatusTransitionException.class)
                .hasMessageContaining("Transition de statut interdite");
        assertThat(profile.getStatus()).isEqualTo(from);
    }

    @Test
    @DisplayName("Une transition vers un statut null est interdite")
    void shouldRejectNullTargetStatus() {
        TestProfile profile = new TestProfile("test@domain.com");

        assertThatThrownBy(() -> profile.changeStatus(null))
                .isInstanceOf(IllegalStatusTransitionException.class);
    }

    @ParameterizedTest
    @EnumSource(ProfileStatus.class)
    void shouldKeepCurrentStatusWhenTransitionIsRejected(ProfileStatus current) {
        TestProfile profile = profileInStatus(current);

        assertThatThrownBy(() -> profile.changeStatus(null))
                .isInstanceOf(IllegalStatusTransitionException.class);
        assertThat(profile.getStatus()).isEqualTo(current);
    }

    private static TestProfile profileInStatus(ProfileStatus status) {
        TestProfile profile = new TestProfile("test@domain.com");
        if (status == ProfileStatus.PENDING) {
            return profile;
        }
        profile.changeStatus(ProfileStatus.ACTIVE);
        if (status == ProfileStatus.SUSPENDED) {
            profile.changeStatus(ProfileStatus.SUSPENDED);
        }
        return profile;
    }
}
