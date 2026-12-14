package ma.youcode.affiliatelink.offer;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.entity.Campaign;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferApiImplTest {

    @Mock
    private CampaignRepository campaignRepository;

    private OfferApi offerApi;

    @BeforeEach
    void setUp() {
        CampaignMapper campaignMapper = Mappers.getMapper(CampaignMapper.class);
        offerApi = new OfferApiImpl(campaignRepository, campaignMapper);
    }

    @Test
    @DisplayName("getCampaign retourne le DTO public si la campagne existe")
    void shouldReturnCampaignDtoWhenFound() {
        // Given
        Offre offre = new Offre(1L, "Offre", "Desc", "https://url.com", Niche.TECH);
        offre.setId(5L);
        Campaign campaign = new Campaign(
                offre, "Campagne API", LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("500"), PayoutModel.CPC, new BigDecimal("0.50")
        );
        campaign.setId(12L);
        when(campaignRepository.findById(12L)).thenReturn(Optional.of(campaign));

        // When
        Optional<CampaignDto> result = offerApi.getCampaign(12L);

        // Then
        assertThat(result).isPresent();
        assertThat(result.get().id()).isEqualTo(12L);
        assertThat(result.get().offreId()).isEqualTo(5L);
        assertThat(result.get().status()).isEqualTo(CampaignStatus.DRAFT);
        assertThat(result.get().advertiserId()).isEqualTo(1L);
        assertThat(result.get().destinationUrl()).isEqualTo("https://url.com");
    }

    @Test
    @DisplayName("getCampaign retourne Optional.empty() si la campagne n'existe pas")
    void shouldReturnEmptyWhenNotFound() {
        // Given
        when(campaignRepository.findById(999L)).thenReturn(Optional.empty());

        // When
        Optional<CampaignDto> result = offerApi.getCampaign(999L);

        // Then
        assertThat(result).isEmpty();
    }
}
