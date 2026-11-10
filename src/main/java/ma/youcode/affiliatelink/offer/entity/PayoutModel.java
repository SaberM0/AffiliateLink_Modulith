package ma.youcode.affiliatelink.offer.entity;

/**
 * Modèles de rémunération possibles pour une campagne d'affiliation.
 * - CPC : Paiement par clic (montant fixe > 0)
 * - CPL : Paiement par inscription / lead (montant fixe > 0)
 * - CPA_FIXED : Paiement par vente (montant fixe > 0)
 * - CPA_PERCENT : Paiement par vente (pourcentage entre 0 et 100)
 */
public enum PayoutModel {
    CPC,
    CPL,
    CPA_FIXED,
    CPA_PERCENT
}
