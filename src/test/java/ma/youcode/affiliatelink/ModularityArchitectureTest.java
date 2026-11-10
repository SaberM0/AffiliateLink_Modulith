package ma.youcode.affiliatelink;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Test de validation de l'architecture modulaire avec Spring Modulith.
 *
 * Exigence stricte du brief (Partie 1 & Partie 2) :
 * - Séparer le public de l'interne
 * - Ouvrir le module common
 * - Créer l'API publique ProfileApi et OfferApi
 * - Un test ApplicationModules.of(...).verify() passe : aucun accès interne, aucune dépendance circulaire.
 */
class ModularityArchitectureTest {

    @Test
    @DisplayName("Vérification que l'architecture Spring Modulith est strictement respectée")
    void verifyArchitecture() {
        ApplicationModules modules = ApplicationModules.of(AffiliateLinkApplication.class);
        modules.verify();
    }
}
