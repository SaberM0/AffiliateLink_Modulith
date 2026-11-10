package ma.youcode.affiliatelink.offer.controller;

import jakarta.validation.Valid;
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
 * Contrôleur REST pour la gestion des offres.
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
    public ResponseEntity<OffreResponse> createOffre(@Valid @RequestBody CreateOffreRequest request) {
        OffreResponse created = offreService.createOffre(request);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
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
    public ResponseEntity<OffreDetailResponse> getOffreById(@PathVariable Long id) {
        OffreDetailResponse detail = offreService.getOffreById(id);
        return ResponseEntity.ok(detail);
    }

    @PutMapping("/{id}")
    public ResponseEntity<OffreResponse> updateOffre(@PathVariable Long id,
                                                     @Valid @RequestBody UpdateOffreRequest request) {
        OffreResponse updated = offreService.updateOffre(id, request);
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/{id}/campaigns")
    public ResponseEntity<CampaignResponse> createCampaign(@PathVariable Long id,
                                                           @Valid @RequestBody CreateCampaignRequest request) {
        CampaignResponse created = campaignService.createCampaign(id, request);

        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/campaigns/{cid}")
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }
}
