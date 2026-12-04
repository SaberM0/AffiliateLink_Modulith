package ma.youcode.affiliatelink.profile.controller;

import jakarta.validation.Valid;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.service.AdminProfileService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST réservé aux opérations d'administration sur les profils (rôle ADMIN requis).
 */
@RestController
@RequestMapping("/api/admin/profiles")
public class AdminProfileController {

    private final AdminProfileService adminProfileService;

    public AdminProfileController(AdminProfileService adminProfileService) {
        this.adminProfileService = adminProfileService;
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> updateProfileStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProfileStatusRequest request) {

        adminProfileService.updateProfileStatus(id, request);
        return ResponseEntity.noContent().build();
    }
}
