package ma.youcode.affiliatelink.security.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés de configuration JWT chargées depuis l'environnement (aucun secret en dur).
 */
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(
        String secret,
        long accessTokenExpirationMs,
        long refreshTokenExpirationMs
) {
}
