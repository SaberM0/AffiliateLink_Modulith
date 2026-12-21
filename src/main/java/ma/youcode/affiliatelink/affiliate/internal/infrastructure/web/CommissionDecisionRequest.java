package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.youcode.affiliatelink.affiliate.api.CommissionDecision;

public record CommissionDecisionRequest(
        @NotNull(message = "La décision est obligatoire")
        CommissionDecision decision,

        @Size(max = 500, message = "Le motif ne peut dépasser 500 caractères")
        String motif
) {
}
