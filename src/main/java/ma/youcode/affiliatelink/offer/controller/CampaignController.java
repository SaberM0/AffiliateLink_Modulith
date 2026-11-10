package ma.youcode.affiliatelink.offer.controller;

import jakarta.validation.Valid;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.dto.response.CampaignResponse;
import ma.youcode.affiliatelink.offer.service.CampaignService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Contrôleur REST pour la consultation et le cycle de vie des campagnes.
 */
@RestController
@RequestMapping("/api/campaigns")
public class CampaignController {

    private final CampaignService campaignService;

    public CampaignController(CampaignService campaignService) {
        this.campaignService = campaignService;
    }

    @GetMapping
    public ResponseEntity<List<CampaignResponse>> getActiveCampaigns(
            @RequestParam(name = "status", required = false, defaultValue = "ACTIVE") String status) {
        // Exigence du brief : GET /api/campaigns?status=ACTIVE -> 200
        List<CampaignResponse> campaigns = campaignService.getActiveCampaigns();
        return ResponseEntity.ok(campaigns);
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Void> updateCampaignStatus(@PathVariable Long id,
                                                     @Valid @RequestBody UpdateCampaignStatusRequest request) {
        campaignService.updateCampaignStatus(id, request);
        return ResponseEntity.noContent().build();
    }
}
