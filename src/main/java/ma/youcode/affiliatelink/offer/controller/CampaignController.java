package ma.youcode.affiliatelink.offer.controller;

import jakarta.validation.Valid;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.dto.response.CampaignResponse;
import ma.youcode.affiliatelink.offer.service.CampaignService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<CampaignResponse>> getActiveCampaigns(
            @RequestParam(name = "status", required = false, defaultValue = "ACTIVE") String status) {
        List<CampaignResponse> campaigns = campaignService.getActiveCampaigns();
        return ResponseEntity.ok(campaigns);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADVERTISER')")
    public ResponseEntity<Void> updateCampaignStatus(@PathVariable Long id,
                                                     @Valid @RequestBody UpdateCampaignStatusRequest request,
                                                     @AuthenticationPrincipal CurrentUser currentUser) {
        campaignService.updateCampaignStatus(id, request, currentUser.profileId());
        return ResponseEntity.noContent().build();
    }
}
