package ma.youcode.affiliatelink.security.service;

import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.EmailAlreadyExistsException;
import ma.youcode.affiliatelink.profile.AdvertiserDto;
import ma.youcode.affiliatelink.profile.AuthProfileDto;
import ma.youcode.affiliatelink.profile.ProfileApi;
import ma.youcode.affiliatelink.profile.PublisherDto;
import ma.youcode.affiliatelink.security.dto.request.LoginRequest;
import ma.youcode.affiliatelink.security.dto.request.RefreshTokenRequest;
import ma.youcode.affiliatelink.security.dto.request.RegisterAdvertiserRequest;
import ma.youcode.affiliatelink.security.dto.request.RegisterPublisherRequest;
import ma.youcode.affiliatelink.security.dto.response.AuthResponse;
import ma.youcode.affiliatelink.security.dto.response.RegisteredAdvertiserResponse;
import ma.youcode.affiliatelink.security.entity.RefreshToken;
import ma.youcode.affiliatelink.security.exception.InvalidTokenException;
import ma.youcode.affiliatelink.security.mapper.AuthMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private ProfileApi profileApi;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtService jwtService;

    @Mock
    private RefreshTokenService refreshTokenService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        AuthMapper authMapper = Mappers.getMapper(AuthMapper.class);
        authService = new AuthServiceImpl(profileApi, authMapper, authenticationManager, jwtService, refreshTokenService);
    }

    @Test
    @DisplayName("Inscription d'un publisher retourne un DTO PENDING sans mot de passe")
    void shouldRegisterPublisher() {
        // Given
        RegisterPublisherRequest request = new RegisterPublisherRequest(
                "pub@test.com", "Secret123!", "Sara", "Ali", Niche.TECH, "Bio", "Maroc"
        );
        PublisherDto expected = new PublisherDto(
                1L, "pub@test.com", "PENDING", Role.PUBLISHER, Instant.now(),
                "Sara", "Ali", Niche.TECH, "Bio", "Maroc"
        );
        when(profileApi.registerPublisher(any())).thenReturn(expected);

        // When
        PublisherDto result = authService.registerPublisher(request);

        // Then
        assertThat(result.status()).isEqualTo("PENDING");
        assertThat(result.role()).isEqualTo(Role.PUBLISHER);
    }

    @Test
    @DisplayName("Inscription échoue avec 409 si l'email existe déjà")
    void shouldPropagateDuplicateEmailOnRegister() {
        // Given
        RegisterAdvertiserRequest request = new RegisterAdvertiserRequest(
                "dup@brand.com", "Secret123!", "Brand", "Tech", "https://brand.com"
        );
        when(profileApi.registerAdvertiser(any())).thenThrow(new EmailAlreadyExistsException());

        // When / Then
        assertThatThrownBy(() -> authService.registerAdvertiser(request))
                .isInstanceOf(EmailAlreadyExistsException.class);
    }

    @Test
    @DisplayName("Inscription d'un advertiser retourne un DTO PENDING avec rôle ADVERTISER")
    void shouldRegisterAdvertiser() {
        // Given
        RegisterAdvertiserRequest request = new RegisterAdvertiserRequest(
                "adv@brand.com", "Secret123!", "Brand", "Tech", "https://brand.com"
        );
        when(profileApi.registerAdvertiser(any())).thenReturn(new AdvertiserDto(
                2L, "adv@brand.com", "Brand", "Tech", "https://brand.com", false
        ));

        // When
        RegisteredAdvertiserResponse response = authService.registerAdvertiser(request);

        // Then
        assertThat(response.status()).isEqualTo("PENDING");
        assertThat(response.role()).isEqualTo(Role.ADVERTISER);
    }

    @Test
    @DisplayName("Connexion réussie délivre un access token et un refresh token")
    void shouldLoginActiveUserAndReturnTokens() {
        // Given
        CurrentUser principal = new CurrentUser(5L, "adv@brand.com", "hash", Role.ADVERTISER, true);
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        when(jwtService.generateAccessToken(principal)).thenReturn("jwt-access");
        when(jwtService.getAccessTokenExpirationSeconds()).thenReturn(900L);
        when(refreshTokenService.createRefreshToken(5L))
                .thenReturn(new RefreshToken("refresh-uuid", 5L, Instant.now().plusSeconds(3600)));

        // When
        AuthResponse response = authService.login(new LoginRequest("adv@brand.com", "Secret123!"));

        // Then
        assertThat(response.accessToken()).isEqualTo("jwt-access");
        assertThat(response.refreshToken()).isEqualTo("refresh-uuid");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.role()).isEqualTo(Role.ADVERTISER);
        assertThat(response.profileId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("Connexion refusée si mot de passe invalide")
    void shouldRejectLoginWhenCredentialsInvalid() {
        // Given
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        // When / Then
        assertThatThrownBy(() -> authService.login(new LoginRequest("adv@brand.com", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    @DisplayName("Connexion refusée si le compte n'est pas actif (PENDING ou SUSPENDED)")
    void shouldRejectLoginWhenAccountNotActive() {
        // Given
        when(authenticationManager.authenticate(any())).thenThrow(new DisabledException("User is disabled"));

        // When / Then
        assertThatThrownBy(() -> authService.login(new LoginRequest("pending@brand.com", "Secret123!")))
                .isInstanceOf(DisabledException.class);
    }

    @Test
    @DisplayName("Renouvellement réussi retourne un nouvel access token et un nouveau refresh token")
    void shouldRefreshSessionWhenTokenAndProfileAreValid() {
        // Given
        RefreshToken existing = new RefreshToken("old-rt", 5L, Instant.now().plusSeconds(3600));
        RefreshToken rotated = new RefreshToken("new-rt", 5L, Instant.now().plusSeconds(7200));
        when(refreshTokenService.verifyAndGetUsableToken("old-rt")).thenReturn(existing);
        when(profileApi.findAuthProfileById(5L))
                .thenReturn(Optional.of(new AuthProfileDto(5L, "adv@brand.com", "hash", Role.ADVERTISER, true)));
        when(jwtService.generateAccessToken(any())).thenReturn("new-jwt");
        when(jwtService.getAccessTokenExpirationSeconds()).thenReturn(900L);
        when(refreshTokenService.rotateRefreshToken(existing)).thenReturn(rotated);

        // When
        AuthResponse response = authService.refresh(new RefreshTokenRequest("old-rt"));

        // Then
        assertThat(response.accessToken()).isEqualTo("new-jwt");
        assertThat(response.refreshToken()).isEqualTo("new-rt");
    }

    @Test
    @DisplayName("Renouvellement refusé si le compte est suspendu")
    void shouldRejectRefreshWhenAccountIsSuspended() {
        // Given
        RefreshToken existing = new RefreshToken("rt", 5L, Instant.now().plusSeconds(3600));
        when(refreshTokenService.verifyAndGetUsableToken("rt")).thenReturn(existing);
        when(profileApi.findAuthProfileById(5L))
                .thenReturn(Optional.of(new AuthProfileDto(5L, "adv@brand.com", "hash", Role.ADVERTISER, false)));

        // When / Then
        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest("rt")))
                .isInstanceOf(InvalidTokenException.class);
        verify(refreshTokenService).revokeAllForProfile(5L);
    }

    @Test
    @DisplayName("Déconnexion révoque le refresh token")
    void shouldRevokeTokenOnLogout() {
        // When
        authService.logout(new RefreshTokenRequest("rt"));

        // Then
        verify(refreshTokenService).revokeToken("rt");
    }
}
