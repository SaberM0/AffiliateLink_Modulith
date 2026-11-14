package ma.youcode.affiliatelink.offer;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.entity.Campaign;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import ma.youcode.affiliatelink.offer.repository.OffreRepository;
import ma.youcode.affiliatelink.profile.ProfileApi;
import ma.youcode.affiliatelink.profile.ProfileSuspended;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@ApplicationModuleTest
class OfferModuleIT extends PostgresContainerSupport {

    @Autowired
    private OffreRepository offreRepository;

    @Autowired
    private CampaignRepository campaignRepository;

    @MockitoBean
    private ProfileApi profileApi;

    @Test
    @DisplayName("Le module offer écoute ProfileSuspended et met les campagnes actives en PAUSED")
    void shouldPauseActiveCampaignsWhenProfileSuspendedIsReceived(Scenario scenario) {
        when(profileApi.isActive(anyLong())).thenReturn(true);

        Offre offre = offreRepository.save(new Offre(55L, "Offre Module", "Desc", "https://module.com", Niche.TECH));
        Campaign campaign = new Campaign(
                offre, "Campagne écoutée",
                LocalDate.now(), LocalDate.now().plusDays(20),
                new BigDecimal("400"), PayoutModel.CPC, new BigDecimal("0.30")
        );
        campaign.changeStatus(CampaignStatus.ACTIVE);
        Campaign saved = campaignRepository.save(campaign);

        scenario.publish(new ProfileSuspended(55L))
                .andWaitForStateChange(() -> campaignRepository.findById(saved.getId())
                        .map(Campaign::getStatus)
                        .orElse(null))
                .andVerify(status -> assertThat(status).isEqualTo(CampaignStatus.PAUSED));
    }
}
