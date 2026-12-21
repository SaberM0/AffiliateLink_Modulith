package ma.youcode.affiliatelink.offer.repository;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.entity.Campaign;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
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

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
class CampaignRepositoryIT extends PostgresContainerSupport {

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private OffreRepository offreRepository;

    @Test
    @DisplayName("La requête JPQL retrouve les campagnes actives d'un advertiser")
    void shouldFindActiveCampaignsByAdvertiserIdViaJpql() {
        Offre offre = offreRepository.save(new Offre(77L, "Offre JPQL", "Desc", "https://jpql.com", Niche.TECH));
        Campaign active = campaign(offre, "Active");
        active.changeStatus(CampaignStatus.ACTIVE);
        campaignRepository.save(active);
        campaignRepository.save(campaign(offre, "Draft"));

        assertThat(campaignRepository.findActiveCampaignsByAdvertiserId(77L, CampaignStatus.ACTIVE))
                .extracting(Campaign::getName)
                .containsExactly("Active");
        assertThat(campaignRepository.findByOffreIdAndStatus(offre.getId(), CampaignStatus.ACTIVE)).isPresent();
        assertThat(campaignRepository.findByStatus(CampaignStatus.DRAFT)).extracting(Campaign::getName).contains("Draft");
    }

    @Test
    @DisplayName("La page par advertiser inclut tous les statuts et exclut les campagnes étrangères")
    void shouldFindAllCampaignStatusesPagedByAdvertiserId() {
        Offre advertiserOffer = offreRepository.save(
                new Offre(77L, "Offre paginée", "Desc", "https://owner.com", Niche.TECH)
        );
        Offre otherAdvertiserOffer = offreRepository.save(
                new Offre(88L, "Offre étrangère", "Desc", "https://other.com", Niche.TECH)
        );

        campaignRepository.save(campaign(advertiserOffer, "Draft"));
        Campaign active = campaign(advertiserOffer, "Active");
        active.changeStatus(CampaignStatus.ACTIVE);
        campaignRepository.save(active);
        Campaign paused = campaign(advertiserOffer, "Paused");
        paused.changeStatus(CampaignStatus.ACTIVE);
        paused.changeStatus(CampaignStatus.PAUSED);
        campaignRepository.save(paused);
        campaignRepository.save(campaign(otherAdvertiserOffer, "Other advertiser"));

        PageRequest pageable = PageRequest.of(0, 2, Sort.by("id").ascending());
        Page<Campaign> firstPage = campaignRepository.findAllByAdvertiserId(77L, pageable);
        Page<Campaign> secondPage = campaignRepository.findAllByAdvertiserId(
                77L, PageRequest.of(1, 2, Sort.by("id").ascending())
        );

        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent())
                .extracting(Campaign::getStatus)
                .containsExactly(CampaignStatus.DRAFT, CampaignStatus.ACTIVE);
        assertThat(secondPage.getContent())
                .extracting(Campaign::getStatus)
                .containsExactly(CampaignStatus.PAUSED);
    }

    private static Campaign campaign(Offre offre, String name) {
        return new Campaign(
                offre, name,
                LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("100"), PayoutModel.CPC, new BigDecimal("0.50")
        );
    }
}
