package ma.youcode.affiliatelink.security.dto.response;

import ma.youcode.affiliatelink.common.Role;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresInSeconds,
        Long profileId,
        Role role
) {
    public AuthResponse(String accessToken, String refreshToken, long expiresInSeconds, Long profileId, Role role) {
        this(accessToken, refreshToken, "Bearer", expiresInSeconds, profileId, role);
    }
}
