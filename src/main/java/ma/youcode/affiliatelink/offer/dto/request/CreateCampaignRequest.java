package ma.youcode.affiliatelink.offer.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO d'entrée sous forme de Record pour la création d'une campagne.
 */
public record CreateCampaignRequest(
        @NotBlank(message = "Le nom de la campagne est obligatoire")
        @Size(max = 150, message = "Le nom de la campagne ne peut dépasser 150 caractères")
        String name,

        @NotNull(message = "La date de début est obligatoire")
        LocalDate startDate,

        @NotNull(message = "La date de fin est obligatoire")
        LocalDate endDate,

        @NotNull(message = "Le budget est obligatoire")
        @DecimalMin(value = "0.01", message = "Le budget doit être strictement positif")
        BigDecimal budget,

        @NotNull(message = "Le modèle de rémunération est obligatoire (CPC, CPL, CPA_FIXED, CPA_PERCENT)")
        PayoutModel payoutModel,

        @NotNull(message = "Le montant ou pourcentage de rémunération est obligatoire")
        @DecimalMin(value = "0.00", message = "Le montant de rémunération ne peut pas être négatif")
        BigDecimal payoutValue
) {}
