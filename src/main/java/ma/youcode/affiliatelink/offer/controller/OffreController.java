package ma.youcode.affiliatelink.offer.controller;

import jakarta.validation.Valid;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.dto.request.CreateCampaignRequest;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.response.CampaignResponse;
import ma.youcode.affiliatelink.offer.dto.response.OffreDetailResponse;
import ma.youcode.affiliatelink.offer.dto.response.OffreResponse;
import ma.youcode.affiliatelink.offer.service.CampaignService;
import ma.youcode.affiliatelink.offer.service.OffreService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/**
 * Contrôleur REST pour la gestion des offres (protégé par rôle et propriété).
 */
@RestController
@RequestMapping("/api/offres")
public class OffreController {

    private final OffreService offreService;
    private final CampaignService campaignService;

    public OffreController(OffreService offreService, CampaignService campaignService) {
        this.offreService = offreService;
        this.campaignService = campaignService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADVERTISER')")
    public ResponseEntity<OffreResponse> createOffre(@Valid @RequestBody CreateOffreRequest request,
                                                     @AuthenticationPrincipal CurrentUser currentUser) {
        OffreResponse created = offreService.createOffre(request, currentUser.profileId());

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Page<OffreResponse>> searchOffres(
            @RequestParam(required = false) Niche niche,
            @RequestParam(required = false) Long advertiserId,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {

        Page<OffreResponse> results = offreService.searchOffres(niche, advertiserId, tag, keyword, pageable);
        return ResponseEntity.ok(results);
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<OffreDetailResponse> getOffreById(@PathVariable Long id) {
        OffreDetailResponse detail = offreService.getOffreById(id);
        return ResponseEntity.ok(detail);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADVERTISER')")
    public ResponseEntity<OffreResponse> updateOffre(@PathVariable Long id,
                                                     @Valid @RequestBody UpdateOffreRequest request,
                                                     @AuthenticationPrincipal CurrentUser currentUser) {
        OffreResponse updated = offreService.updateOffre(id, request, currentUser.profileId());
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/{id}/campaigns")
    @PreAuthorize("hasRole('ADVERTISER')")
    public ResponseEntity<CampaignResponse> createCampaign(@PathVariable Long id,
                                                           @Valid @RequestBody CreateCampaignRequest request,
                                                           @AuthenticationPrincipal CurrentUser currentUser) {
        CampaignResponse created = campaignService.createCampaign(id, request, currentUser.profileId());

        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/campaigns/{cid}")
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }
}
