package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.youcode.affiliatelink.affiliate.api.ConversionType;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Requête de déclaration de conversion envoyée par une marque (postback).
 */
public record PostbackRequest(
        @NotNull(message = "L'identifiant de clic (clickId) est obligatoire")
        UUID clickId,

        @NotBlank(message = "Le numéro de commande (orderId) est obligatoire")
        @Size(max = 150, message = "Le numéro de commande ne peut dépasser 150 caractères")
        String orderId,

        @NotNull(message = "Le type de conversion est obligatoire (LEAD ou SALE)")
        ConversionType type,

        @DecimalMin(value = "0.01", message = "Le montant de commande doit être strictement positif")
        BigDecimal amount
) {
}
