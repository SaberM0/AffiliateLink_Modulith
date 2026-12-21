package ma.youcode.affiliatelink.offer.dto.request;

import jakarta.validation.constraints.NotNull;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;

/**
 * DTO d'entrée sous forme de Record pour la mise à jour du statut d'une campagne.
 */
public record UpdateCampaignStatusRequest(
        @NotNull(message = "Le statut cible est obligatoire (valeurs autorisées : DRAFT, ACTIVE, PAUSED, ENDED, ARCHIVED)")
        CampaignStatus status
) {}
