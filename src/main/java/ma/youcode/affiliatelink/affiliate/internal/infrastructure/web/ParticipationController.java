package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import ma.youcode.affiliatelink.affiliate.api.ParticipationResponse;
import ma.youcode.affiliatelink.affiliate.internal.application.ParticipationService;
import ma.youcode.affiliatelink.common.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/campaigns/{campaignId}/participations")
public class ParticipationController {

    private final ParticipationService participationService;
    public ParticipationController(ParticipationService participationService) {
        this.participationService = participationService;
    }

    @PostMapping
    @PreAuthorize("hasRole('PUBLISHER')")
    public ResponseEntity<ParticipationResponse> joinCampaign(
            @PathVariable Long campaignId,
            @AuthenticationPrincipal CurrentUser currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(participationService.join(campaignId, currentUser.profileId()));
    }
}