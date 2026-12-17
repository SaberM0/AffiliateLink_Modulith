package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.domain.ParticipationStatus;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackingServiceTest {

    private static final UUID PARTICIPATION_ID = UUID.randomUUID();
    private static final Instant FIXED_NOW = Instant.parse("2026-12-10T10:00:00Z");

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private ClickRepository clickRepository;

    @Mock
    private OfferApi offerApi;

    @Mock
    private CommissionService commissionService;

    @Mock
    private ProfileApi profileApi;

    private TrackingService trackingService;

    @BeforeEach
    void setUp() {
        AffiliateProperties properties = new AffiliateProperties();
        properties.setIpPepper("test-pepper");
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        trackingService = new TrackingService(
                participationRepository, clickRepository, offerApi, properties, commissionService, profileApi,
                fixedClock
        );
    }

    @Test
    @DisplayName("Scénario 2.1 : enregistre un clic facturable avec IP hachée SHA-256 salée et clickId UUID")
    void shouldRegisterBillableClickWithPepperedIpHash() throws Exception {
        Participation participation = participation(ParticipationStatus.ACTIVE);
        when(participationRepository.findByAffiliateCode("affiliate-code")).thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(42L)).thenReturn(Optional.of(campaign(CampaignStatus.ACTIVE)));
        when(profileApi.lockAdvertiserAndIsActive(9L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(42L)).thenReturn(Optional.of(campaign(CampaignStatus.ACTIVE)));
        when(clickRepository.existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(
                eq(PARTICIPATION_ID), any(), eq(FIXED_NOW.minusSeconds(600))
        )).thenReturn(false);
        when(clickRepository.save(any(Click.class))).thenAnswer(invocation -> {
            Click saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        TrackingService.RedirectInfo result = trackingService.registerClick("affiliate-code", "203.0.113.5");

        ArgumentCaptor<Click> clickCaptor = ArgumentCaptor.forClass(Click.class);
        verify(clickRepository).save(clickCaptor.capture());
        Click click = clickCaptor.getValue();

        assertThat(result.destinationUrl()).isEqualTo("https://brand.example/landing");
        assertThat(result.clickId()).isEqualTo(click.getClickId());
        assertThat(click.getId()).isNotNull();
        assertThat(click.getClickId()).isNotNull();
        assertThat(click.isBillable()).isTrue();
        assertThat(click.getParticipationId()).isEqualTo(PARTICIPATION_ID);
        assertThat(click.getCampaignId()).isEqualTo(42L);
        assertThat(click.getAdvertiserId()).isEqualTo(9L);
        assertThat(click.getIpHash()).isEqualTo(hash("203.0.113.5:test-pepper"));
        assertThat(click.getIpHash()).doesNotContain("203.0.113.5");
        assertThat(click.getCreatedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    @DisplayName("Scénario 2.2 : un clic répété dans les 10 minutes est non facturable mais redirige")
    void shouldMarkClickNonBillableWhenRecentBillableClickExists() {
        Participation participation = participation(ParticipationStatus.ACTIVE);
        when(participationRepository.findByAffiliateCode("affiliate-code")).thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(42L)).thenReturn(Optional.of(campaign(CampaignStatus.ACTIVE)));
        when(profileApi.lockAdvertiserAndIsActive(9L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(42L)).thenReturn(Optional.of(campaign(CampaignStatus.ACTIVE)));
        when(clickRepository.existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(
                any(), any(), any()
        )).thenReturn(true);
        when(clickRepository.save(any(Click.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TrackingService.RedirectInfo result = trackingService.registerClick("affiliate-code", "203.0.113.5");

        ArgumentCaptor<Click> clickCaptor = ArgumentCaptor.forClass(Click.class);
        verify(clickRepository).save(clickCaptor.capture());
        assertThat(clickCaptor.getValue().isBillable()).isFalse();
        assertThat(result.clickId()).isEqualTo(clickCaptor.getValue().getClickId());
    }

    @Test
    @DisplayName("Scénario 2.1 : code inconnu -> 404 PARTICIPATION_NOT_FOUND sans enregistrer de clic")
    void shouldReturnNotFoundWhenParticipationDoesNotExist() {
        when(participationRepository.findByAffiliateCode("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> trackingService.registerClick("missing", "203.0.113.5"))
                .isInstanceOf(ParticipationException.class)
                .satisfies(exception -> {
                    ParticipationException pe = (ParticipationException) exception;
                    assertThat(pe.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(pe.getCode()).isEqualTo("PARTICIPATION_NOT_FOUND");
                });

        verify(offerApi, never()).getCampaign(any());
        verify(offerApi, never()).lockCampaignForUpdate(any());
        verify(clickRepository, never()).save(any());
    }

    @Test
    @DisplayName("Participation désactivée -> 404 PARTICIPATION_DISABLED")
    void shouldReturnNotFoundWhenParticipationIsDisabled() {
        Participation participation = participation(ParticipationStatus.DISABLED);
        when(participationRepository.findByAffiliateCode("affiliate-code")).thenReturn(Optional.of(participation));

        assertThatThrownBy(() -> trackingService.registerClick("affiliate-code", "203.0.113.5"))
                .isInstanceOf(ParticipationException.class)
                .satisfies(exception -> {
                    ParticipationException pe = (ParticipationException) exception;
                    assertThat(pe.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(pe.getCode()).isEqualTo("PARTICIPATION_DISABLED");
                });

        verify(clickRepository, never()).save(any());
    }

    @Test
    @DisplayName("Campagne en pause -> 404 CAMPAIGN_NOT_ACTIVE")
    void shouldReturnNotFoundWhenCampaignIsPaused() {
        Participation participation = participation(ParticipationStatus.ACTIVE);
        when(participationRepository.findByAffiliateCode("affiliate-code")).thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(42L)).thenReturn(Optional.of(campaign(CampaignStatus.PAUSED)));
        when(profileApi.lockAdvertiserAndIsActive(9L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(42L)).thenReturn(Optional.of(campaign(CampaignStatus.PAUSED)));

        assertThatThrownBy(() -> trackingService.registerClick("affiliate-code", "203.0.113.5"))
                .isInstanceOf(ParticipationException.class)
                .satisfies(exception -> {
                    ParticipationException pe = (ParticipationException) exception;
                    assertThat(pe.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(pe.getCode()).isEqualTo("CAMPAIGN_NOT_ACTIVE");
                });

        verify(clickRepository, never()).save(any());
    }

    @Test
    @DisplayName("Campagne CPC : un clic facturable déclenche la création de commission, un clic répété non")
    void shouldCreateCommissionOnlyForBillableClickOnCpcCampaign() {
        Participation participation = participation(ParticipationStatus.ACTIVE);
        CampaignDto cpcCampaign = new CampaignDto(
                42L, 10L, "Sérum éclat", null, null,
                new BigDecimal("1000"), PayoutModel.CPC, new BigDecimal("400"),
                CampaignStatus.ACTIVE, 9L, "https://brand.example/serum"
        );
        when(participationRepository.findByAffiliateCode("affiliate-code")).thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(42L)).thenReturn(Optional.of(cpcCampaign));
        when(profileApi.lockAdvertiserAndIsActive(9L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(42L)).thenReturn(Optional.of(cpcCampaign));
        when(clickRepository.existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(any(), any(), any()))
                .thenReturn(false)
                .thenReturn(true);
        when(commissionService.tryReserveForBillableClick(cpcCampaign)).thenReturn(true);
        when(clickRepository.save(any(Click.class))).thenAnswer(inv -> inv.getArgument(0));

        trackingService.registerClick("affiliate-code", "203.0.113.5");
        trackingService.registerClick("affiliate-code", "203.0.113.5");

        verify(commissionService).tryReserveForBillableClick(cpcCampaign);
        verify(commissionService).createForBillableClick(any(Click.class), eq(7L), eq(cpcCampaign));
    }

    @Test
    @DisplayName("Budget CPC insuffisant : clic non facturable mais redirection conservée")
    void shouldKeepRedirectAndPersistNonBillableClickWhenCpcBudgetIsInsufficient() {
        Participation participation = participation(ParticipationStatus.ACTIVE);
        CampaignDto cpcCampaign = new CampaignDto(
                42L, 10L, "Sérum éclat", null, null,
                new BigDecimal("1000"), PayoutModel.CPC, new BigDecimal("400"),
                CampaignStatus.ACTIVE, 9L, "https://brand.example/serum"
        );
        when(participationRepository.findByAffiliateCode("affiliate-code")).thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(42L)).thenReturn(Optional.of(cpcCampaign));
        when(profileApi.lockAdvertiserAndIsActive(9L)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(42L)).thenReturn(Optional.of(cpcCampaign));
        when(clickRepository.existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(any(), any(), any()))
                .thenReturn(false);
        when(commissionService.tryReserveForBillableClick(cpcCampaign)).thenReturn(false);
        when(clickRepository.save(any(Click.class))).thenAnswer(inv -> inv.getArgument(0));

        TrackingService.RedirectInfo result = trackingService.registerClick("affiliate-code", "203.0.113.5");

        ArgumentCaptor<Click> clickCaptor = ArgumentCaptor.forClass(Click.class);
        verify(clickRepository).save(clickCaptor.capture());
        assertThat(clickCaptor.getValue().isBillable()).isFalse();
        assertThat(result.destinationUrl()).isEqualTo(cpcCampaign.destinationUrl());
        verify(commissionService, never()).createForBillableClick(any(), any(), any());
    }

    @Test
    @DisplayName("Advertiser suspendu : aucun clic ni réservation")
    void shouldRejectClickWhenAdvertiserIsSuspended() {
        when(participationRepository.findByAffiliateCode("affiliate-code"))
                .thenReturn(Optional.of(participation(ParticipationStatus.ACTIVE)));
        when(offerApi.getCampaign(42L)).thenReturn(Optional.of(campaign(CampaignStatus.ACTIVE)));
        when(profileApi.lockAdvertiserAndIsActive(9L)).thenReturn(false);

        assertThatThrownBy(() -> trackingService.registerClick("affiliate-code", "203.0.113.5"))
                .isInstanceOf(ParticipationException.class)
                .satisfies(exception -> {
                    ParticipationException pe = (ParticipationException) exception;
                    assertThat(pe.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(pe.getCode()).isEqualTo("ADVERTISER_NOT_ACTIVE");
                });

        verify(clickRepository, never()).save(any());
        verify(commissionService, never()).tryReserveForBillableClick(any());
    }

    private static Participation participation(ParticipationStatus status) {
        Participation participation = new Participation(7L, 42L, "affiliate-code");
        participation.setId(PARTICIPATION_ID);
        participation.setStatus(status);
        return participation;
    }

    private static CampaignDto campaign(CampaignStatus status) {
        return new CampaignDto(
                42L,
                10L,
                "Crème solaire",
                null,
                null,
                new BigDecimal("1000"),
                PayoutModel.CPA_FIXED,
                new BigDecimal("50"),
                status,
                9L,
                "https://brand.example/landing"
        );
    }

    private static String hash(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }
}
