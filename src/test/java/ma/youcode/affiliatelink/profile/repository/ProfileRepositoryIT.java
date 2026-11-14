package ma.youcode.affiliatelink.profile.repository;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.profile.entity.Advertiser;
import ma.youcode.affiliatelink.profile.entity.Publisher;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
class ProfileRepositoryIT extends PostgresContainerSupport {

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private AdvertiserRepository advertiserRepository;

    @Autowired
    private PublisherRepository publisherRepository;

    @Test
    @DisplayName("existsByEmail détecte un email déjà utilisé par un publisher ou un advertiser")
    void shouldDetectEmailAlreadyUsedAcrossProfileTypes() {
        publisherRepository.save(new Publisher(
                "shared@example.com", "Jean", "Dupont", Niche.TECH, "Bio", "France"
        ));

        assertThat(profileRepository.existsByEmail("shared@example.com")).isTrue();
        assertThat(profileRepository.existsByEmail("inconnu@example.com")).isFalse();

        advertiserRepository.save(new Advertiser(
                "brand@example.com", "Brand", "Tech", "https://brand.com"
        ));

        assertThat(profileRepository.findByEmail("brand@example.com")).isPresent();
    }
}
