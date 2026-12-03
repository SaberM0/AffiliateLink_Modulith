package ma.youcode.affiliatelink.security.config;

import ma.youcode.affiliatelink.profile.ProfileApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Initialise le compte administrateur initial uniquement si les variables d'environnement
 * APP_ADMIN_EMAIL et APP_ADMIN_PASSWORD sont configurées (aucun secret dans le code).
 */
@Component
public class AdminBootstrapRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final ProfileApi profileApi;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;

    public AdminBootstrapRunner(ProfileApi profileApi,
                                PasswordEncoder passwordEncoder,
                                @Value("${app.security.admin.email:}") String adminEmail,
                                @Value("${app.security.admin.password:}") String adminPassword) {
        this.profileApi = profileApi;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            log.info("Variables APP_ADMIN_EMAIL / APP_ADMIN_PASSWORD non définies : aucun administrateur auto-créé.");
            return;
        }
        profileApi.createAdminIfAbsent(adminEmail.trim(), passwordEncoder.encode(adminPassword));
    }
}
