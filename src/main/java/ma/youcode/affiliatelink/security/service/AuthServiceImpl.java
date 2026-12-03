package ma.youcode.affiliatelink.security.service;

import ma.youcode.affiliatelink.common.CurrentUser;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service principal gérant l'inscription, l'authentification JWT,
 * le renouvellement de session et la déconnexion.
 */
@Service
@Transactional
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

    private final ProfileApi profileApi;
    private final AuthMapper authMapper;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public AuthServiceImpl(ProfileApi profileApi,
                           AuthMapper authMapper,
                           AuthenticationManager authenticationManager,
                           JwtService jwtService,
                           RefreshTokenService refreshTokenService) {
        this.profileApi = profileApi;
        this.authMapper = authMapper;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
    }

    @Override
    public PublisherDto registerPublisher(RegisterPublisherRequest request) {
        PublisherDto registered = profileApi.registerPublisher(authMapper.toCommand(request));
        log.info("Inscription publisher terminée pour le profil ID : {}", registered.id());
        return registered;
    }

    @Override
    public RegisteredAdvertiserResponse registerAdvertiser(RegisterAdvertiserRequest request) {
        var dto = profileApi.registerAdvertiser(authMapper.toCommand(request));
        log.info("Inscription advertiser terminée pour le profil ID : {}", dto.id());
        return authMapper.toRegisteredAdvertiserResponse(dto);
    }

    @Override
    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password())
        );

        CurrentUser user = (CurrentUser) authentication.getPrincipal();
        String accessToken = jwtService.generateAccessToken(user);
        RefreshToken refreshToken = refreshTokenService.createRefreshToken(user.profileId());

        log.info("Connexion réussie pour le profil ID : {}, rôle : {}", user.profileId(), user.role());
        return new AuthResponse(
                accessToken,
                refreshToken.getToken(),
                jwtService.getAccessTokenExpirationSeconds(),
                user.profileId(),
                user.role()
        );
    }

    @Override
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshToken existingToken = refreshTokenService.verifyAndGetUsableToken(request.refreshToken());

        AuthProfileDto profile = profileApi.findAuthProfileById(existingToken.getProfileId())
                .orElseThrow(() -> new InvalidTokenException("Compte associé introuvable."));

        if (!profile.active()) {
            refreshTokenService.revokeAllForProfile(profile.id());
            log.warn("Renouvellement refusé : le profil ID {} n'est pas actif", profile.id());
            throw new InvalidTokenException("Votre compte n'est plus actif.");
        }

        CurrentUser currentUser = new CurrentUser(
                profile.id(),
                profile.email(),
                profile.passwordHash(),
                profile.role(),
                profile.active()
        );

        String newAccessToken = jwtService.generateAccessToken(currentUser);
        RefreshToken rotatedToken = refreshTokenService.rotateRefreshToken(existingToken);

        log.info("Session renouvelée pour le profil ID : {}", profile.id());
        return new AuthResponse(
                newAccessToken,
                rotatedToken.getToken(),
                jwtService.getAccessTokenExpirationSeconds(),
                profile.id(),
                profile.role()
        );
    }

    @Override
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public void logout(RefreshTokenRequest request) {
        refreshTokenService.revokeToken(request.refreshToken());
    }
}
