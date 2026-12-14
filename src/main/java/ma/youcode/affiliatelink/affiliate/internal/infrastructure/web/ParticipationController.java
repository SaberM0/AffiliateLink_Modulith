package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import ma.youcode.affiliatelink.affiliate.api.ParticipationResponse;
import ma.youcode.affiliatelink.affiliate.internal.application.ParticipationService;
import ma.youcode.affiliatelink.common.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/campaigns/{campaignId}/participations")
public class ParticipationController {

    private final ParticipationService participationService;

    public ParticipationController(ParticipationService participationService) {
        this.participationService = participationService;
    }

    @PostMapping
    @PreAuthorize("hasRole('PUBLISHER')")
    public ResponseEntity<ParticipationResponse> join(
            @PathVariable Long campaignId,
            @AuthenticationPrincipal CurrentUser currentUser) {
        ParticipationResponse response = participationService.join(campaignId, currentUser.profileId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
