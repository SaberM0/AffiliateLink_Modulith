package ma.youcode.affiliatelink.security.service;

import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.profile.AuthProfileDto;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileUserDetailsServiceTest {

    @Mock
    private ProfileApi profileApi;

    private ProfileUserDetailsService userDetailsService;

    @BeforeEach
    void setUp() {
        userDetailsService = new ProfileUserDetailsService(profileApi);
    }

    @Test
    @DisplayName("Charge un CurrentUser avec le rôle et le statut actif")
    void shouldLoadUserDetailsWhenEmailExists() {
        // Given
        when(profileApi.findAuthProfileByEmail("adv@brand.com"))
                .thenReturn(Optional.of(new AuthProfileDto(3L, "adv@brand.com", "bcrypt-hash", Role.ADVERTISER, true)));

        // When
        UserDetails details = userDetailsService.loadUserByUsername("adv@brand.com");

        // Then
        assertThat(details).isInstanceOf(CurrentUser.class);
        assertThat(details.isEnabled()).isTrue();
        assertThat(details.getAuthorities()).extracting("authority").containsExactly("ROLE_ADVERTISER");
    }

    @Test
    @DisplayName("Lève UsernameNotFoundException si l'email est inconnu")
    void shouldThrowWhenEmailNotFound() {
        // Given
        when(profileApi.findAuthProfileByEmail("missing@brand.com")).thenReturn(Optional.empty());

        // When / Then
        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("missing@brand.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
