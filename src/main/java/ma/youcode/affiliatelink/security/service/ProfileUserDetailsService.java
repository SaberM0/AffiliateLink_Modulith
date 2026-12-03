package ma.youcode.affiliatelink.security.service;

import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.profile.AuthProfileDto;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Charge l'utilisateur depuis le module profile via l'API publique ProfileApi.
 */
@Service
public class ProfileUserDetailsService implements UserDetailsService {

    private final ProfileApi profileApi;

    public ProfileUserDetailsService(ProfileApi profileApi) {
        this.profileApi = profileApi;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        AuthProfileDto profile = profileApi.findAuthProfileByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Identifiants invalides."));

        return new CurrentUser(
                profile.id(),
                profile.email(),
                profile.passwordHash(),
                profile.role(),
                profile.active()
        );
    }
}
