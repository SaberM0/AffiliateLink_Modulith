package ma.youcode.affiliatelink.offer.service;

import jakarta.persistence.EntityManager;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.offer.api.CampaignPromotionStopped;
import ma.youcode.affiliatelink.offer.dto.request.CreateCampaignRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.dto.response.CampaignResponse;
import ma.youcode.affiliatelink.offer.entity.Campaign;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatelink.offer.repository.CampaignRepository;
import ma.youcode.affiliatelink.offer.repository.OffreRepository;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {

    @Mock
    private CampaignRepository campaignRepository;

    @Mock
    private OffreRepository offreRepository;

    @Mock
    private ProfileApi profileApi;

    @Mock
    private EntityManager entityManager;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private CampaignService campaignService;

    @BeforeEach
    void setUp() {
        CampaignMapper campaignMapper = Mappers.getMapper(CampaignMapper.class);
        campaignService = new CampaignServiceImpl(
                campaignRepository, offreRepository, campaignMapper, profileApi, entityManager, eventPublisher
        );
    }

    @Test
    @DisplayName("La création d'une campagne est refusée avec AccessDeniedException si l'offre appartient à un autre advertiser")
    void shouldRejectCampaignWhenAdvertiserIsNotOwner() {
        // Given
        Offre offre = offre(8L);
        when(offreRepository.findById(8L)).thenReturn(Optional.of(offre));

        // When / Then
        assertThatThrownBy(() -> campaignService.createCampaign(8L, createRequest(), 99L))
                .isInstanceOf(AccessDeniedException.class);
        verify(campaignRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("ENDED ne publie pas d'événement d'arrêt de promotion")
    void shouldNotPublishPromotionStoppedWhenCampaignEnds() {
        Offre offre = offre(8L);
        Campaign campaign = campaign(offre, 2L);
        campaign.changeStatus(CampaignStatus.ACTIVE);
        when(campaignRepository.findById(2L)).thenReturn(Optional.of(campaign));
        when(offreRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(offre));
        when(campaignRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(campaign));

        campaignService.updateCampaignStatus(
                2L, new UpdateCampaignStatusRequest(CampaignStatus.ENDED), 1L
        );

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.ENDED);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("La pause budgétaire publie l'arrêt uniquement lors d'une transition effective")
    void shouldPauseActiveCampaignForBudgetExhaustionAndPublishOnce() {
        Offre offre = offre(8L);
        Campaign campaign = campaign(offre, 2L);
        campaign.changeStatus(CampaignStatus.ACTIVE);
        when(campaignRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(campaign));

        campaignService.pauseCampaignForBudgetExhaustion(2L);
        campaignService.pauseCampaignForBudgetExhaustion(2L);

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        verify(eventPublisher, times(1)).publishEvent(new CampaignPromotionStopped(2L));
    }

    @Test
    @DisplayName("La création d'une campagne est refusée si l'advertiser n'est pas actif")
    void shouldRejectCampaignWhenAdvertiserIsNotActive() {
        // Given
        Offre offre = offre(8L);
        when(offreRepository.findById(8L)).thenReturn(Optional.of(offre));
        when(profileApi.isActive(1L)).thenReturn(false);

        // When / Then
        assertThatThrownBy(() -> campaignService.createCampaign(8L, createRequest(), 1L))
                .isInstanceOf(BusinessRuleViolationException.class);
        verify(campaignRepository, never()).save(any());
    }

    @Test
    void shouldCreateCampaignInDraftWhenAdvertiserIsActive() {
        Offre offre = offre(8L);
        when(offreRepository.findById(8L)).thenReturn(Optional.of(offre));
        when(profileApi.isActive(1L)).thenReturn(true);
        when(campaignRepository.save(any(Campaign.class))).thenAnswer(invocation -> {
            Campaign saved = invocation.getArgument(0);
            saved.setId(42L);
            return saved;
        });

        CampaignResponse response = campaignService.createCampaign(8L, createRequest(), 1L);

        assertThat(response.status()).isEqualTo(CampaignStatus.DRAFT);
        assertThat(response.id()).isEqualTo(42L);
    }

    @Test
    @DisplayName("Activer une campagne met en pause la campagne active de la même offre")
    void shouldPauseCurrentlyActiveCampaignWhenActivatingAnother() {
        Offre offre = offre(8L);
        Campaign current = campaign(offre, 1L);
        current.changeStatus(CampaignStatus.ACTIVE);
        Campaign incoming = campaign(offre, 2L);
        when(campaignRepository.findById(2L)).thenReturn(Optional.of(incoming));
        when(profileApi.lockAdvertiserAndIsActive(1L)).thenReturn(true);
        when(offreRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(offre));
        when(campaignRepository.findCampaignIdsByOffreIdOrderByIdAsc(8L)).thenReturn(List.of(1L, 2L));
        when(campaignRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(current));
        when(campaignRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(incoming));

        campaignService.updateCampaignStatus(2L, new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE), 1L);

        assertThat(current.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        assertThat(incoming.getStatus()).isEqualTo(CampaignStatus.ACTIVE);
        verify(campaignRepository).save(current);
        verify(campaignRepository).save(incoming);
        verify(eventPublisher).publishEvent(new CampaignPromotionStopped(1L));
    }

    @Test
    @DisplayName("Une campagne peut être archivée par le service")
    void shouldArchiveCampaign() {
        Offre offre = offre(8L);
        Campaign campaign = campaign(offre, 2L);
        when(campaignRepository.findById(2L)).thenReturn(Optional.of(campaign));
        when(offreRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(offre));
        when(campaignRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(campaign));

        campaignService.updateCampaignStatus(
                2L, new UpdateCampaignStatusRequest(CampaignStatus.ARCHIVED), 1L
        );

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.ARCHIVED);
        verify(campaignRepository).save(campaign);
        verify(eventPublisher).publishEvent(new CampaignPromotionStopped(2L));
    }

    @ParameterizedTest
    @EnumSource(CampaignStatus.class)
    @DisplayName("Aucune transition depuis ARCHIVED n'est acceptée par le service")
    void shouldRejectEveryTransitionFromArchived(CampaignStatus targetStatus) {
        Offre offre = offre(8L);
        Campaign campaign = campaign(offre, 2L);
        campaign.changeStatus(CampaignStatus.ARCHIVED);
        when(campaignRepository.findById(2L)).thenReturn(Optional.of(campaign));
        when(offreRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(offre));
        if (targetStatus == CampaignStatus.ACTIVE) {
            when(profileApi.lockAdvertiserAndIsActive(1L)).thenReturn(true);
            when(campaignRepository.findCampaignIdsByOffreIdOrderByIdAsc(8L)).thenReturn(List.of(2L));
        }
        when(campaignRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(campaign));

        assertThatThrownBy(() -> campaignService.updateCampaignStatus(
                2L, new UpdateCampaignStatusRequest(targetStatus), 1L
        )).isInstanceOf(IllegalStatusTransitionException.class);

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.ARCHIVED);
        verify(campaignRepository, never()).save(any());
    }

    @Test
    @DisplayName("Changement de statut refusé avec AccessDeniedException si l'advertiser n'est pas propriétaire")
    void shouldRejectStatusUpdateWhenNotOwner() {
        // Given
        Offre offre = offre(8L);
        Campaign campaign = campaign(offre, 2L);
        when(campaignRepository.findById(2L)).thenReturn(Optional.of(campaign));

        // When / Then
        assertThatThrownBy(() -> campaignService.updateCampaignStatus(
                2L, new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE), 99L
        )).isInstanceOf(AccessDeniedException.class);
        verify(campaignRepository, never()).save(any());
    }

    @Test
    void shouldFailWhenCampaignDoesNotExist() {
        when(campaignRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> campaignService.updateCampaignStatus(
                404L, new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE), 1L
        )).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldReturnActiveCampaigns() {
        Offre offre = offre(8L);
        Campaign active = campaign(offre, 1L);
        active.changeStatus(CampaignStatus.ACTIVE);
        when(campaignRepository.findByStatus(CampaignStatus.ACTIVE)).thenReturn(List.of(active));

        assertThat(campaignService.getActiveCampaigns())
                .extracting(CampaignResponse::status)
                .containsExactly(CampaignStatus.ACTIVE);
    }

    @Test
    @DisplayName("La suspension d'un advertiser met ses campagnes actives en PAUSED")
    void shouldPauseActiveCampaignsForAdvertiser() {
        Offre offre = offre(8L);
        Campaign active = campaign(offre, 7L);
        active.changeStatus(CampaignStatus.ACTIVE);
        when(profileApi.lockAdvertiserAndIsActive(1L)).thenReturn(false);
        when(offreRepository.findByAdvertiserId(1L)).thenReturn(List.of(offre));
        when(offreRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(offre));
        when(campaignRepository.findCampaignIdsByOffreIdAndStatusOrderByIdAsc(8L, CampaignStatus.ACTIVE))
                .thenReturn(List.of(7L));
        when(campaignRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(active));

        campaignService.pauseActiveCampaignsForAdvertiser(1L);

        assertThat(active.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        verify(campaignRepository).save(active);
        verify(eventPublisher).publishEvent(new CampaignPromotionStopped(7L));
    }

    @Test
    @DisplayName("Un événement de suspension obsolète est ignoré si l'advertiser est réactivé")
    void shouldIgnoreStaleSuspensionEventForActiveAdvertiser() {
        when(profileApi.lockAdvertiserAndIsActive(1L)).thenReturn(true);

        campaignService.pauseActiveCampaignsForAdvertiser(1L);

        verify(offreRepository, never()).findByAdvertiserId(any());
        verify(campaignRepository, never()).save(any());
    }

    private static CreateCampaignRequest createRequest() {
        return new CreateCampaignRequest(
                "Campagne Noël",
                LocalDate.now(),
                LocalDate.now().plusDays(20),
                new BigDecimal("500"),
                PayoutModel.CPC,
                new BigDecimal("0.40")
        );
    }

    private static Offre offre(Long id) {
        Offre offre = new Offre(1L, "Offre", "Desc", "https://landing.com", Niche.TECH);
        offre.setId(id);
        return offre;
    }

    private static Campaign campaign(Offre offre, Long id) {
        Campaign campaign = new Campaign(
                offre, "Campagne " + id,
                LocalDate.now(), LocalDate.now().plusDays(15),
                new BigDecimal("200"), PayoutModel.CPC, new BigDecimal("0.20")
        );
        campaign.setId(id);
        return campaign;
    }
}
