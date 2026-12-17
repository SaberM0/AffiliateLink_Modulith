package ma.youcode.affiliatelink.profile;

import ma.youcode.affiliatelink.common.Role;

import java.util.Optional;

/**
 * API publique du module profile, exposée aux autres modules Spring Modulith.
 */
public interface ProfileApi {

    boolean isActive(Long profileId);

    boolean lockAdvertiserAndIsActive(Long advertiserId);

    Optional<AdvertiserDto> getAdvertiser(Long advertiserId);

    Optional<AuthProfileDto> findAuthProfileByEmail(String email);

    Optional<AuthProfileDto> findAuthProfileById(Long profileId);

    PublisherDto registerPublisher(RegisterPublisherCommand command);

    AdvertiserDto registerAdvertiser(RegisterAdvertiserCommand command);

    void createAdminIfAbsent(String email, String encodedPassword);
}
