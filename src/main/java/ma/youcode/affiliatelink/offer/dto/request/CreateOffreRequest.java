package ma.youcode.affiliatelink.offer.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.youcode.affiliatelink.common.Niche;

import java.util.Set;

/**
 * DTO d'entrée sous forme de Record pour la création d'une offre par un advertiser.
 */
public record CreateOffreRequest(
        @NotNull(message = "L'identifiant de l'advertiser est obligatoire")
        Long advertiserId,

        @NotBlank(message = "Le titre de l'offre est obligatoire")
        @Size(max = 200, message = "Le titre ne peut dépasser 200 caractères")
        String title,

        String description,

        @NotBlank(message = "L'URL de la page de destination est obligatoire")
        @Size(max = 500, message = "L'URL ne peut dépasser 500 caractères")
        String landingUrl,

        @NotNull(message = "La niche thématique est obligatoire")
        Niche niche,

        Set<String> tags
) {}
