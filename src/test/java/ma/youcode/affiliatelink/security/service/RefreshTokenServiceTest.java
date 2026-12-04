package ma.youcode.affiliatelink.security.service;

import ma.youcode.affiliatelink.security.config.JwtProperties;
import ma.youcode.affiliatelink.security.entity.RefreshToken;
import ma.youcode.affiliatelink.security.exception.InvalidTokenException;
import ma.youcode.affiliatelink.security.repository.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private RefreshTokenService refreshTokenService;

    @BeforeEach
    void setUp() {
        JwtProperties props = new JwtProperties("dGVzdC1rZXktMzItYnl0ZXM=", 900_000L, 604_800_000L);
        refreshTokenService = new RefreshTokenService(refreshTokenRepository, props);
    }

    @Test
    @DisplayName("Crée et sauvegarde un refresh token non révoqué avec date d'expiration future")
    void shouldCreateValidRefreshToken() {
        // Given
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        RefreshToken token = refreshTokenService.createRefreshToken(7L);

        // Then
        assertThat(token.getProfileId()).isEqualTo(7L);
        assertThat(token.getToken()).isNotBlank();
        assertThat(token.isRevoked()).isFalse();
        assertThat(token.isExpired()).isFalse();
    }

    @Test
    @DisplayName("Refuse un refresh token inexistant")
    void shouldRejectNonExistentRefreshToken() {
        // Given
        when(refreshTokenRepository.findByToken("unknown")).thenReturn(Optional.empty());

        // When / Then
        assertThatThrownBy(() -> refreshTokenService.verifyAndGetUsableToken("unknown"))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    @DisplayName("Refuse un refresh token révoqué")
    void shouldRejectRevokedRefreshToken() {
        // Given
        RefreshToken token = new RefreshToken("revoked-token", 7L, Instant.now().plusSeconds(3600));
        token.revoke();
        when(refreshTokenRepository.findByToken("revoked-token")).thenReturn(Optional.of(token));

        // When / Then
        assertThatThrownBy(() -> refreshTokenService.verifyAndGetUsableToken("revoked-token"))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessageContaining("révoqué");
    }

    @Test
    @DisplayName("Refuse un refresh token expiré et le marque révoqué")
    void shouldRejectExpiredRefreshToken() {
        // Given
        RefreshToken expired = new RefreshToken("expired-token", 7L, Instant.now().minusSeconds(60));
        when(refreshTokenRepository.findByToken("expired-token")).thenReturn(Optional.of(expired));

        // When / Then
        assertThatThrownBy(() -> refreshTokenService.verifyAndGetUsableToken("expired-token"))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessageContaining("expiré");
        assertThat(expired.isRevoked()).isTrue();
        verify(refreshTokenRepository).save(expired);
    }

    @Test
    @DisplayName("La rotation révoque l'ancien refresh token et en crée un nouveau")
    void shouldRotateRefreshToken() {
        // Given
        RefreshToken existing = new RefreshToken("old-token", 7L, Instant.now().plusSeconds(3600));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        RefreshToken rotated = refreshTokenService.rotateRefreshToken(existing);

        // Then
        assertThat(existing.isRevoked()).isTrue();
        assertThat(rotated.getToken()).isNotEqualTo("old-token");
        assertThat(rotated.isRevoked()).isFalse();
    }

    @Test
    @DisplayName("La déconnexion révoque le refresh token existant")
    void shouldRevokeTokenOnLogout() {
        // Given
        RefreshToken existing = new RefreshToken("active-token", 7L, Instant.now().plusSeconds(3600));
        when(refreshTokenRepository.findByToken("active-token")).thenReturn(Optional.of(existing));

        // When
        refreshTokenService.revokeToken("active-token");

        // Then
        assertThat(existing.isRevoked()).isTrue();
        verify(refreshTokenRepository).save(existing);
    }
}
