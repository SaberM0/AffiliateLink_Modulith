package ma.youcode.affiliatelink.security.controller;

import jakarta.validation.Valid;
import ma.youcode.affiliatelink.profile.PublisherDto;
import ma.youcode.affiliatelink.security.dto.request.LoginRequest;
import ma.youcode.affiliatelink.security.dto.request.RefreshTokenRequest;
import ma.youcode.affiliatelink.security.dto.request.RegisterAdvertiserRequest;
import ma.youcode.affiliatelink.security.dto.request.RegisterPublisherRequest;
import ma.youcode.affiliatelink.security.dto.response.AuthResponse;
import ma.youcode.affiliatelink.security.dto.response.RegisteredAdvertiserResponse;
import ma.youcode.affiliatelink.security.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/**
 * Contrôleur REST d'authentification (inscription, connexion JWT, renouvellement et déconnexion).
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register/publisher")
    public ResponseEntity<PublisherDto> registerPublisher(@Valid @RequestBody RegisterPublisherRequest request) {
        PublisherDto created = authService.registerPublisher(request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/publishers/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/register/advertiser")
    public ResponseEntity<RegisteredAdvertiserResponse> registerAdvertiser(
            @Valid @RequestBody RegisterAdvertiserRequest request) {
        RegisteredAdvertiserResponse created = authService.registerAdvertiser(request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/advertisers/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request);
        return ResponseEntity.noContent().build();
    }
}
