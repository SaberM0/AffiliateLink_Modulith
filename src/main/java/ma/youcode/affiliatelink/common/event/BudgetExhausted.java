package ma.youcode.affiliatelink.common.event;

/**
 * Événement publié lorsqu'une campagne n'a plus assez de budget disponible.
 *
 * @param campaignId L'identifiant de la campagne dont le budget est épuisé.
 */
public record BudgetExhausted(Long campaignId) {
}
