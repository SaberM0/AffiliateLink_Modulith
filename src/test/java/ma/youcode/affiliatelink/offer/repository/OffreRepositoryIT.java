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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
class OffreRepositoryIT extends PostgresContainerSupport {

    @Autowired
    private OffreRepository offreRepository;

    @Autowired
    private TagRepository tagRepository;

    private Offre techAudio;
    private Offre sportShoes;

    @BeforeEach
    void setUp() {
        Tag audio = tagRepository.save(new Tag("audio"));
        Tag running = tagRepository.save(new Tag("running"));

        techAudio = new Offre(10L, "Casque Audio Bluetooth", "Audio HD", "https://audio.com", Niche.TECH);
        techAudio.setTags(Set.of(audio));
        techAudio = offreRepository.save(techAudio);

        sportShoes = new Offre(11L, "Baskets Running", "Course", "https://run.com", Niche.SPORT);
        sportShoes.setTags(Set.of(running));
        sportShoes = offreRepository.save(sportShoes);

        offreRepository.save(new Offre(10L, "Montre Connectée", "GPS", "https://watch.com", Niche.TECH));
    }

    @Test
    @DisplayName("Recherche par niche seule")
    void shouldFilterByNicheOnly() {
        Page<Offre> page = offreRepository.findAll(
                OffreSpecifications.withCriteria(Niche.TECH, null, null, null),
                PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(Offre::getTitle)
                .contains("Casque Audio Bluetooth", "Montre Connectée")
                .doesNotContain("Baskets Running");
    }

    @Test
    @DisplayName("Recherche par advertiser seule")
    void shouldFilterByAdvertiserOnly() {
        Page<Offre> page = offreRepository.findAll(
                OffreSpecifications.withCriteria(null, 11L, null, null),
                PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(Offre::getTitle).containsExactly("Baskets Running");
    }

    @Test
    @DisplayName("Recherche par tag seul")
    void shouldFilterByTagOnly() {
        Page<Offre> page = offreRepository.findAll(
                OffreSpecifications.withCriteria(null, null, "AUDIO", null),
                PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(Offre::getTitle).containsExactly("Casque Audio Bluetooth");
    }

    @Test
    @DisplayName("Recherche par mot-clé seul")
    void shouldFilterByKeywordOnly() {
        Page<Offre> page = offreRepository.findAll(
                OffreSpecifications.withCriteria(null, null, null, "baskets"),
                PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(Offre::getTitle).containsExactly("Baskets Running");
    }

    @Test
    @DisplayName("Recherche par combinaison de critères")
    void shouldFilterByCombinedCriteria() {
        Page<Offre> page = offreRepository.findAll(
                OffreSpecifications.withCriteria(Niche.TECH, 10L, "audio", "casque"),
                PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(Offre::getTitle).containsExactly("Casque Audio Bluetooth");
    }

    @Test
    @DisplayName("Recherche sans critère retourne toutes les offres")
    void shouldReturnAllWhenNoCriteria() {
        Page<Offre> page = offreRepository.findAll(
                OffreSpecifications.withCriteria(null, null, null, null),
                PageRequest.of(0, 10)
        );

        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    @DisplayName("Pagination et tri des offres par titre croissant")
    void shouldPaginateAndSortOffres() {
        Page<Offre> firstPage = offreRepository.findAll(
                OffreSpecifications.withCriteria(null, null, null, null),
                PageRequest.of(0, 2, Sort.by("title").ascending())
        );

        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent()).hasSize(2);
        assertThat(firstPage.getContent().get(0).getTitle())
                .isLessThanOrEqualTo(firstPage.getContent().get(1).getTitle());
    }
}
