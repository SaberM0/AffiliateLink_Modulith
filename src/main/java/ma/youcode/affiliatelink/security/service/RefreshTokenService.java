package ma.youcode.affiliatelink.security.service;

import ma.youcode.affiliatelink.security.config.JwtProperties;
import ma.youcode.affiliatelink.security.entity.RefreshToken;
import ma.youcode.affiliatelink.security.exception.InvalidTokenException;
import ma.youcode.affiliatelink.security.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Service gérant le cycle de vie des Refresh Tokens (création, rotation, vérification et révocation).
 */
@Service
@Transactional
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProperties jwtProperties;

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository, JwtProperties jwtProperties) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtProperties = jwtProperties;
    }

    public RefreshToken createRefreshToken(Long profileId) {
        RefreshToken refreshToken = new RefreshToken(
                UUID.randomUUID().toString(),
                profileId,
                Instant.now().plusMillis(jwtProperties.refreshTokenExpirationMs())
        );
        RefreshToken saved = refreshTokenRepository.save(refreshToken);
        log.debug("Refresh token créé pour le profil ID : {}", profileId);
        return saved;
    }

    @Transactional(noRollbackFor = InvalidTokenException.class)
    public RefreshToken verifyAndGetUsableToken(String token) {
        RefreshToken refreshToken = refreshTokenRepository.findByToken(token)
                .orElseThrow(() -> {
                    log.warn("Tentative d'utilisation d'un refresh token inexistant");
                    return new InvalidTokenException("Refresh token invalide.");
                });

        if (refreshToken.isRevoked()) {
            log.warn("Tentative d'utilisation d'un refresh token révoqué pour le profil ID : {}", refreshToken.getProfileId());
            throw new InvalidTokenException("Ce refresh token a été révoqué.");
        }

        if (refreshToken.isExpired()) {
            refreshToken.revoke();
            refreshTokenRepository.save(refreshToken);
            log.warn("Refresh token expiré pour le profil ID : {}", refreshToken.getProfileId());
            throw new InvalidTokenException("Ce refresh token a expiré.");
        }

        return refreshToken;
    }

    public RefreshToken rotateRefreshToken(RefreshToken existingToken) {
        existingToken.revoke();
        refreshTokenRepository.save(existingToken);
        return createRefreshToken(existingToken.getProfileId());
    }

    public void revokeToken(String token) {
        RefreshToken refreshToken = refreshTokenRepository.findByToken(token)
                .orElseThrow(() -> {
                    log.warn("Tentative de déconnexion avec un refresh token inexistant");
                    return new InvalidTokenException("Refresh token invalide.");
                });

        if (!refreshToken.isRevoked()) {
            refreshToken.revoke();
            refreshTokenRepository.save(refreshToken);
            log.info("Refresh token révoqué suite à la déconnexion du profil ID : {}", refreshToken.getProfileId());
        }
    }

    public void revokeAllForProfile(Long profileId) {
        refreshTokenRepository.revokeAllActiveByProfileId(profileId);
        log.info("Tous les refresh tokens actifs ont été révoqués pour le profil ID : {}", profileId);
    }
}
