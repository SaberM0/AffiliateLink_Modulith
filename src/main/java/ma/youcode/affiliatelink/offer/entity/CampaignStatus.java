package ma.youcode.affiliatelink.offer.entity;

import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;

/**
 * Statuts possibles d'une campagne publicitaire.
 *
 * Machine à états et transitions autorisées :
 * - DRAFT   -> ACTIVE
 * - ACTIVE  -> PAUSED, ENDED
 * - PAUSED  -> ACTIVE, ENDED
 * - ENDED   -> aucune (état terminal)
 *
 * Toute autre transition lève une IllegalStatusTransitionException (HTTP 409).
 */
public enum CampaignStatus {
    DRAFT,
    ACTIVE,
    PAUSED,
    ENDED;

    public void validateTransition(CampaignStatus targetStatus) {
        if (targetStatus == null) {
            throw new IllegalStatusTransitionException("Le statut cible ne peut pas être null.");
        }

        boolean isAllowed = switch (this) {
            case DRAFT -> targetStatus == ACTIVE;
            case ACTIVE -> targetStatus == PAUSED || targetStatus == ENDED;
            case PAUSED -> targetStatus == ACTIVE || targetStatus == ENDED;
            case ENDED -> false;
        };

        if (!isAllowed) {
            throw new IllegalStatusTransitionException(
                    String.format("Transition de statut de campagne interdite : impossible de passer de '%s' à '%s'.",
                            this, targetStatus)
            );
        }
    }
}
