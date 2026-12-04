package ma.youcode.affiliatelink.profile.controller;

import ma.youcode.affiliatelink.profile.dto.response.AdvertiserResponse;
import ma.youcode.affiliatelink.profile.service.AdvertiserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Contrôleur REST de consultation des Advertisers (protégé par rôle et propriété).
 * L'inscription publique s'effectue via POST /api/auth/register/advertiser.
 */
@RestController
@RequestMapping("/api/advertisers")
public class AdvertiserController {

    private final AdvertiserService advertiserService;

    public AdvertiserController(AdvertiserService advertiserService) {
        this.advertiserService = advertiserService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdvertiserResponse>> getAllAdvertisers() {
        List<AdvertiserResponse> advertisers = advertiserService.getAllAdvertisers();
        return ResponseEntity.ok(advertisers);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('ADVERTISER') and #id == authentication.principal.profileId())")
    public ResponseEntity<AdvertiserResponse> getAdvertiserById(@PathVariable Long id) {
        AdvertiserResponse advertiser = advertiserService.getAdvertiserById(id);
        return ResponseEntity.ok(advertiser);
    }
}
