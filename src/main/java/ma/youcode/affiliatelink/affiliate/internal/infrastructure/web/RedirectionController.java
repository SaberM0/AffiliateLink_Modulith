package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;
import ma.youcode.affiliatelink.affiliate.internal.application.TrackingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
public class RedirectionController {

    private final TrackingService trackingService;

    public RedirectionController(TrackingService trackingService) {
        this.trackingService = trackingService;
    }

    @GetMapping("/r/{affiliateCode}")
    public ResponseEntity<Void> redirect(@PathVariable String affiliateCode, HttpServletRequest request) {
        String ipAddress = getClientIpAddress(request);
        TrackingService.RedirectInfo redirectInfo = trackingService.registerClick(affiliateCode, ipAddress);
        URI destination = URI.create(
                redirectInfo.destinationUrl() + "?aff_click_id=" + redirectInfo.clickId()
        );
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(destination)
                .build();
    }

    private String getClientIpAddress(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",", 2)[0].trim();
        }
        return request.getRemoteAddr();
    }
}
