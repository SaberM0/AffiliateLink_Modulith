package ma.youcode.affiliatelink;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityArchitectureTest {

    @Test
    @DisplayName("verify() confirme l'absence d'accès interne et de cycle entre modules")
    void shouldVerifyModulithArchitecture() {
        ApplicationModules modules = ApplicationModules.of(AffiliateLinkApplication.class);

        modules.verify();
    }
}
