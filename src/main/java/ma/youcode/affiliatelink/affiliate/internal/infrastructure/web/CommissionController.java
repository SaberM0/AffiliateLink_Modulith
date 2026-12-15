package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import jakarta.validation.Valid;
import ma.youcode.affiliatelink.affiliate.api.CommissionResponse;
import ma.youcode.affiliatelink.affiliate.internal.application.CommissionService;
import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import ma.youcode.affiliatelink.common.CurrentUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/commissions")
public class CommissionController {

    private final CommissionService commissionService;

    public CommissionController(CommissionService commissionService) {
        this.commissionService = commissionService;
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADVERTISER')")
    public ResponseEntity<CommissionResponse> decide(
            @PathVariable UUID id,
            @Valid @RequestBody CommissionDecisionRequest request,
            @AuthenticationPrincipal CurrentUser currentUser) {
        Commission commission = commissionService.decide(
                currentUser.profileId(),
                id,
                request.decision(),
                request.motif()
        );
        return ResponseEntity.ok(toResponse(commission));
    }

    private static CommissionResponse toResponse(Commission commission) {
        return new CommissionResponse(
                commission.getId(),
                commission.getCampaignId(),
                commission.getAdvertiserId(),
                commission.getPublisherId(),
                commission.getAmount(),
                commission.getStatus(),
                commission.getRejectionReason(),
                commission.getCreatedAt(),
                commission.getDecidedAt()
        );
    }
}
