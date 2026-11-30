package ma.youcode.affiliatelink.offer.repository;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.Tag;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
class TagRepositoryIT extends PostgresContainerSupport {

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private OffreRepository offreRepository;

    @Autowired
    private CampaignRepository campaignRepository;

    @BeforeEach
    void setUp() {
        campaignRepository.deleteAllInBatch();
        offreRepository.deleteAll();
        offreRepository.flush();
        tagRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("Un tag est partagé entre plusieurs offres sans duplication")
    void shouldShareTagBetweenOffres() {
        // Given
        Tag tech = tagRepository.save(new Tag("Tech"));
        Offre first = new Offre(1L, "Offre A", "Desc", "https://a.com", Niche.TECH);
        first.setTags(Set.of(tech));
        Offre second = new Offre(2L, "Offre B", "Desc", "https://b.com", Niche.TECH);
        second.setTags(Set.of(tech));

        // When
        offreRepository.save(first);
        offreRepository.save(second);

        // Then
        assertThat(tagRepository.findByName("tech")).isPresent();
        assertThat(tagRepository.count()).isEqualTo(1);
        assertThat(tagRepository.existsByName("tech")).isTrue();
    }
}
