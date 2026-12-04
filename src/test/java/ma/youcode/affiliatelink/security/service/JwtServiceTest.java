package ma.youcode.affiliatelink.security.service;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.security.config.JwtProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET = Base64.getEncoder()
            .encodeToString("unit-test-hmac-sha256-secret-key-32-bytes!".getBytes());

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties(TEST_SECRET, 900_000L, 604_800_000L);
        jwtService = new JwtService(properties);
    }

    @Test
    @DisplayName("Génère un access token valide contenant l'email et le valide avec succès")
    void shouldGenerateAndValidateAccessToken() {
        // Given
        CurrentUser user = new CurrentUser(10L, "adv@brand.com", "hash", Role.ADVERTISER, true);

        // When
        String token = jwtService.generateAccessToken(user);

        // Then
        assertThat(token).isNotBlank();
        assertThat(jwtService.extractEmail(token)).isEqualTo("adv@brand.com");
        assertThat(jwtService.isTokenValid(token, "adv@brand.com")).isTrue();
        assertThat(jwtService.isTokenValid(token, "other@brand.com")).isFalse();
        assertThat(jwtService.getAccessTokenExpirationSeconds()).isEqualTo(900L);
    }

    @Test
    @DisplayName("Rejette un token expiré avec ExpiredJwtException")
    void shouldRejectExpiredAccessToken() {
        // Given
        JwtService expiredJwtService = new JwtService(new JwtProperties(TEST_SECRET, -1_000L, 604_800_000L));
        CurrentUser user = new CurrentUser(10L, "adv@brand.com", "hash", Role.ADVERTISER, true);
        String expiredToken = expiredJwtService.generateAccessToken(user);

        // When / Then
        assertThatThrownBy(() -> jwtService.extractEmail(expiredToken))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    @DisplayName("Rejette un token signé avec une autre clé ou altéré")
    void shouldRejectTamperedOrWrongSignatureToken() {
        // Given
        CurrentUser user = new CurrentUser(10L, "adv@brand.com", "hash", Role.ADVERTISER, true);
        String token = jwtService.generateAccessToken(user);
        String tamperedToken = token.substring(0, token.length() - 4) + "AAAA";

        // When / Then
        assertThatThrownBy(() -> jwtService.extractEmail(tamperedToken))
                .isInstanceOf(JwtException.class);
    }
}
