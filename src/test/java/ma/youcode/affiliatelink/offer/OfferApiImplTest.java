package ma.youcode.affiliatelink.offer;

import jakarta.persistence.EntityManager;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.entity.Campaign;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import ma.youcode.affiliatelink.offer.service.CampaignService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferApiImplTest {

    @Mock
    private CampaignRepository campaignRepository;

    @Mock
    private EntityManager entityManager;

    @Mock
    private CampaignService campaignService;

    private OfferApi offerApi;

    @BeforeEach
    void setUp() {
        CampaignMapper campaignMapper = Mappers.getMapper(CampaignMapper.class);
        offerApi = new OfferApiImpl(campaignRepository, campaignMapper, entityManager, campaignService);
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

    @Test
    @DisplayName("lockCampaignForUpdate retourne le DTO après le verrouillage et le rafraîchissement")
    void shouldReturnLockedCampaignDto() {
        Offre offre = new Offre(1L, "Offre", "Desc", "https://url.com", Niche.TECH);
        offre.setId(5L);
        Campaign campaign = new Campaign(
                offre, "Campagne API", LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("500"), PayoutModel.CPC, new BigDecimal("0.50")
        );
        campaign.setId(12L);
        when(campaignRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(campaign));

        Optional<CampaignDto> result = offerApi.lockCampaignForUpdate(12L);

        assertThat(result).isPresent();
        assertThat(result.get().status()).isEqualTo(CampaignStatus.DRAFT);
        org.mockito.Mockito.verify(entityManager)
                .refresh(campaign, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
    }

    @Test
    @DisplayName("getCampaignsByAdvertiserId mappe la page publique et conserve sa pagination")
    void shouldReturnPagedCampaignDtosForAdvertiser() {
        Offre offre = new Offre(1L, "Offre", "Desc", "https://url.com", Niche.TECH);
        offre.setId(5L);
        Campaign campaign = new Campaign(
                offre, "Campagne API", LocalDate.now(), LocalDate.now().plusDays(10),
                new BigDecimal("500"), PayoutModel.CPC, new BigDecimal("0.50")
        );
        campaign.setId(12L);
        PageRequest pageable = PageRequest.of(1, 1, Sort.by("id").ascending());
        when(campaignRepository.findAllByAdvertiserId(1L, pageable))
                .thenReturn(new PageImpl<>(List.of(campaign), pageable, 2));

        Page<CampaignDto> result = offerApi.getCampaignsByAdvertiserId(1L, pageable);

        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getTotalPages()).isEqualTo(2);
        assertThat(result.getNumber()).isEqualTo(1);
        assertThat(result.getContent())
                .extracting(CampaignDto::id)
                .containsExactly(12L);
        assertThat(result.getContent().get(0).advertiserId()).isEqualTo(1L);
    }
}
