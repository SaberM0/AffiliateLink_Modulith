package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.api.ParticipationResponse;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.domain.ParticipationStatus;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParticipationServiceTest {

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private ProfileApi profileApi;

    @Mock
    private OfferApi offerApi;

    private ParticipationService participationService;

    @BeforeEach
    void setUp() {
        participationService = new ParticipationService(participationRepository, profileApi, offerApi);
    }

    @Test
    @DisplayName("Rejoint une campagne active avec un code affilié de 16 caractères")
    void shouldJoinActiveCampaign() {
        when(profileApi.isActive(7L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(12L)).thenReturn(Optional.of(campaign(CampaignStatus.ACTIVE)));
        when(participationRepository.save(any(Participation.class))).thenAnswer(invocation -> {
            Participation participation = invocation.getArgument(0);
            participation.setId(UUID.randomUUID());
            return participation;
        });

        ParticipationResponse response = participationService.join(12L, 7L);

        assertThat(response.participationId()).isNotNull();
        assertThat(response.affiliateCode()).matches("[A-Za-z0-9]{16}");
        assertThat(response.affiliateUrl()).isEqualTo("/r/" + response.affiliateCode());
        verify(participationRepository).save(any(Participation.class));
    }

    @Test
    void shouldRejectInactivePublisher() {
        when(profileApi.isActive(7L)).thenReturn(false);

        assertParticipationFailure(12L, 7L, HttpStatus.CONFLICT, "PUBLISHER_NOT_ACTIVE");
        verify(offerApi, never()).lockCampaignForUpdate(any());
        verify(participationRepository, never()).save(any());
    }

    @Test
    void shouldRejectMissingCampaign() {
        when(profileApi.isActive(7L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(12L)).thenReturn(Optional.empty());

        assertParticipationFailure(12L, 7L, HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND");
        verify(participationRepository, never()).save(any());
    }

    @Test
    void shouldRejectInactiveCampaign() {
        when(profileApi.isActive(7L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(12L)).thenReturn(Optional.of(campaign(CampaignStatus.PAUSED)));

        assertParticipationFailure(12L, 7L, HttpStatus.CONFLICT, "CAMPAIGN_NOT_ACTIVE");
        verify(participationRepository, never()).save(any());
    }

    @Test
    void shouldRejectDuplicateParticipation() {
        when(profileApi.isActive(7L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(12L)).thenReturn(Optional.of(campaign(CampaignStatus.ACTIVE)));
        when(participationRepository.existsByPublisherIdAndCampaignId(7L, 12L)).thenReturn(true);

        assertParticipationFailure(12L, 7L, HttpStatus.CONFLICT, "ALREADY_PARTICIPATING");
        verify(participationRepository, never()).save(any());
    }

    @Test
    void shouldStopAfterFiveCollidingCodes() {
        when(profileApi.isActive(7L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(12L)).thenReturn(Optional.of(campaign(CampaignStatus.ACTIVE)));
        when(participationRepository.existsByAffiliateCode(anyString())).thenReturn(true);

        assertParticipationFailure(12L, 7L, HttpStatus.CONFLICT, "AFFILIATE_CODE_GENERATION_FAILED");
        verify(participationRepository, times(5)).existsByAffiliateCode(anyString());
        verify(participationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Désactive uniquement les participations actives d'une campagne")
    void shouldDisableOnlyActiveParticipationsForCampaign() {
        Participation active = new Participation(7L, 12L, "ACTIVE1234567890");
        Participation disabled = new Participation(8L, 12L, "DISABLED123456");
        disabled.deactivate();
        when(participationRepository.findByCampaignIdAndStatus(12L, ParticipationStatus.ACTIVE))
                .thenReturn(List.of(active));

        participationService.disableActiveForCampaign(12L);

        assertThat(active.getStatus()).isEqualTo(ParticipationStatus.DISABLED);
        assertThat(disabled.getStatus()).isEqualTo(ParticipationStatus.DISABLED);
        verify(participationRepository).saveAll(List.of(active));
    }

    private void assertParticipationFailure(Long campaignId, Long publisherId, HttpStatus status, String code) {
        assertThatThrownBy(() -> participationService.join(campaignId, publisherId))
                .isInstanceOf(ParticipationException.class)
                .satisfies(exception -> {
                    ParticipationException participationException = (ParticipationException) exception;
                    assertThat(participationException.getStatus()).isEqualTo(status);
                    assertThat(participationException.getCode()).isEqualTo(code);
                });
    }

    private static CampaignDto campaign(CampaignStatus status) {
        return new CampaignDto(
                12L,
                4L,
                "Campaign",
                LocalDate.now(),
                LocalDate.now().plusDays(10),
                new BigDecimal("100"),
                PayoutModel.CPC,
                new BigDecimal("1"),
                status,
                2L,
                "https://example.com"
        );
    }
}
