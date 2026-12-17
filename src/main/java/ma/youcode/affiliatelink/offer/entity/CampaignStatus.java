package ma.youcode.affiliatelink.offer.entity;

import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;

/**
 * Statuts possibles d'une campagne publicitaire.
 *
 * Machine à états et transitions autorisées :
 * - DRAFT   -> ACTIVE, ARCHIVED
 * - ACTIVE  -> PAUSED, ENDED, ARCHIVED
 * - PAUSED  -> ACTIVE, ENDED, ARCHIVED
 * - ENDED   -> ARCHIVED
 * - ARCHIVED -> aucune (état terminal)
 *
 * Toute autre transition lève une IllegalStatusTransitionException (HTTP 409).
 */
public enum CampaignStatus {
    DRAFT,
    ACTIVE,
    PAUSED,
    ENDED,
    ARCHIVED;

    public void validateTransition(CampaignStatus targetStatus) {
        if (targetStatus == null) {
            throw new IllegalStatusTransitionException("Le statut cible ne peut pas être null.");
        }

        boolean isAllowed = switch (this) {
            case DRAFT -> targetStatus == ACTIVE || targetStatus == ARCHIVED;
            case ACTIVE -> targetStatus == PAUSED || targetStatus == ENDED || targetStatus == ARCHIVED;
            case PAUSED -> targetStatus == ACTIVE || targetStatus == ENDED || targetStatus == ARCHIVED;
            case ENDED -> targetStatus == ARCHIVED;
            case ARCHIVED -> false;
        };

        if (!isAllowed) {
            throw new IllegalStatusTransitionException(
                    String.format("Transition de statut de campagne interdite : impossible de passer de '%s' à '%s'.",
                            this, targetStatus)
            );
        }
    }
}
