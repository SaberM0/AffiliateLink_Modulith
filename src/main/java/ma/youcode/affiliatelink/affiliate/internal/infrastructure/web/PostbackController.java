package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import jakarta.validation.Valid;
import ma.youcode.affiliatelink.affiliate.api.ConversionResponse;
import ma.youcode.affiliatelink.affiliate.internal.application.ConversionService;
import ma.youcode.affiliatelink.common.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST pour la déclaration des conversions par postback (rôle ADVERTISER).
 */
@RestController
@RequestMapping("/api/v1/postbacks")
public class PostbackController {

    private final ConversionService conversionService;

    public PostbackController(ConversionService conversionService) {
        this.conversionService = conversionService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADVERTISER')")
    public ResponseEntity<ConversionResponse> declarePostback(
            @Valid @RequestBody PostbackRequest request,
            @AuthenticationPrincipal CurrentUser currentUser) {
        ConversionService.PostbackResult result = conversionService.register(currentUser.profileId(), request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.response());
    }
}
