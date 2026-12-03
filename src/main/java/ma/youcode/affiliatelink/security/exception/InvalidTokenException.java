package ma.youcode.affiliatelink.security.exception;

import org.springframework.security.core.AuthenticationException;

/**
 * Exception levée lorsqu'un token JWT ou Refresh Token est invalide, expiré ou révoqué (HTTP 401).
 */
public class InvalidTokenException extends AuthenticationException {

    public InvalidTokenException(String message) {
        super(message);
    }
}
