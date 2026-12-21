package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.api.ConversionType;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Conversion;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ConversionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.web.PostbackRequest;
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
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversionServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Long SALMA_ID = 10L;
    private static final Long KARIM_ID = 20L;
    private static final Long AMINE_ID = 30L;
    private static final Long CAMPAIGN_ID = 100L;
    private static final UUID PARTICIPATION_ID = UUID.randomUUID();
    private static final UUID CLICK_ID = UUID.randomUUID();

    @Mock
    private ConversionRepository conversionRepository;

    @Mock
    private ClickRepository clickRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private OfferApi offerApi;

    @Mock
    private ProfileApi profileApi;

    @Mock
    private BudgetService budgetService;

    @Mock
    private CommissionService commissionService;

    private ConversionService conversionService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        conversionService = new ConversionService(
                conversionRepository, clickRepository, participationRepository, offerApi, profileApi,
                budgetService, commissionService, clock
        );
    }

    @Test
    @DisplayName("Scénario 3.1 : Salma déclare une vente valide sur sa campagne CPA -> conversion créée")
    void shouldRegisterSaleConversionForOwnCampaign() {
        CampaignDto campaignDto = campaign(SALMA_ID, PayoutModel.CPA_FIXED);
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA_ID, "CMD-1001")).thenReturn(Optional.empty());
        when(clickRepository.findByClickId(CLICK_ID)).thenReturn(Optional.of(click(SALMA_ID, FIXED_NOW.minusSeconds(60))));
        when(profileApi.lockAdvertiserAndIsActive(SALMA_ID)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(CAMPAIGN_ID)).thenReturn(Optional.of(campaignDto));
        when(participationRepository.findById(PARTICIPATION_ID)).thenReturn(Optional.of(participation()));
        when(commissionService.calculateAmount(campaignDto, null)).thenReturn(new BigDecimal("50.00"));
        when(conversionRepository.save(any(Conversion.class))).thenAnswer(inv -> {
            Conversion c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        ConversionService.PostbackResult result = conversionService.register(
                SALMA_ID, new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.SALE, null)
        );

        assertThat(result.created()).isTrue();
        assertThat(result.response().conversionId()).isNotNull();
        assertThat(result.response().orderId()).isEqualTo("CMD-1001");
        assertThat(result.response().type()).isEqualTo(ConversionType.SALE);
        verify(budgetService).reserveForPostback(campaignDto, new BigDecimal("50.00"));
        verify(conversionRepository).save(any(Conversion.class));
        verify(commissionService).createCommissionForConversion(any(Conversion.class), any(BigDecimal.class));
    }

    @Test
    @DisplayName("Scénario 3.2 : idempotence — un second envoi de CMD-1001 retourne l'existante sans créer")
    void shouldReturnExistingConversionOnDuplicatePostback() {
        Conversion existing = new Conversion(
                CLICK_ID, PARTICIPATION_ID, CAMPAIGN_ID, SALMA_ID, AMINE_ID,
                "CMD-1001", ConversionType.SALE, null, FIXED_NOW.minusSeconds(10)
        );
        existing.setId(UUID.randomUUID());
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA_ID, "CMD-1001")).thenReturn(Optional.of(existing));

        ConversionService.PostbackResult result = conversionService.register(
                SALMA_ID, new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.SALE, null)
        );

        assertThat(result.created()).isFalse();
        assertThat(result.response().conversionId()).isEqualTo(existing.getId());
        verify(clickRepository, never()).findByClickId(any());
        verify(conversionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Scénario 3.3 #1 : clic inconnu -> 404 CLICK_NOT_FOUND")
    void shouldRejectUnknownClick() {
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA_ID, "CMD-1001")).thenReturn(Optional.empty());
        when(clickRepository.findByClickId(CLICK_ID)).thenReturn(Optional.empty());

        assertFailure(SALMA_ID, new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.SALE, null),
                HttpStatus.NOT_FOUND, "CLICK_NOT_FOUND");
        verify(conversionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Scénario 3.3 #2 : clic d'une campagne d'une autre marque (Karim) -> 403 FORBIDDEN_CAMPAIGN")
    void shouldRejectClickBelongingToAnotherAdvertiser() {
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA_ID, "CMD-1001")).thenReturn(Optional.empty());
        when(clickRepository.findByClickId(CLICK_ID)).thenReturn(Optional.of(click(KARIM_ID, FIXED_NOW.minusSeconds(30))));

        assertFailure(SALMA_ID, new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.SALE, null),
                HttpStatus.FORBIDDEN, "FORBIDDEN_CAMPAIGN");
        verify(conversionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Scénario 3.3 #3 : clic de plus de 30 jours -> 409 ATTRIBUTION_WINDOW_EXPIRED")
    void shouldRejectClickOlderThan30Days() {
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA_ID, "CMD-1001")).thenReturn(Optional.empty());
        Instant expired = FIXED_NOW.minus(Duration.ofDays(30)).minusSeconds(1);
        when(clickRepository.findByClickId(CLICK_ID)).thenReturn(Optional.of(click(SALMA_ID, expired)));
        when(profileApi.lockAdvertiserAndIsActive(SALMA_ID)).thenReturn(true);

        assertFailure(SALMA_ID, new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.SALE, null),
                HttpStatus.CONFLICT, "ATTRIBUTION_WINDOW_EXPIRED");
        verify(conversionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Scénario 3.3 #4 : inscription (LEAD) sur une campagne CPA -> 409 INCOMPATIBLE_CONVERSION_TYPE")
    void shouldRejectIncompatibleConversionType() {
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA_ID, "CMD-1001")).thenReturn(Optional.empty());
        when(clickRepository.findByClickId(CLICK_ID)).thenReturn(Optional.of(click(SALMA_ID, FIXED_NOW.minusSeconds(30))));
        when(profileApi.lockAdvertiserAndIsActive(SALMA_ID)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(CAMPAIGN_ID)).thenReturn(Optional.of(campaign(SALMA_ID, PayoutModel.CPA_FIXED)));

        assertFailure(SALMA_ID, new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.LEAD, null),
                HttpStatus.CONFLICT, "INCOMPATIBLE_CONVERSION_TYPE");
        verify(conversionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Déclaration sur campagne CPC refusée -> 409 INCOMPATIBLE_CONVERSION_TYPE")
    void shouldRejectPostbackOnCpcCampaign() {
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA_ID, "CMD-1001")).thenReturn(Optional.empty());
        when(clickRepository.findByClickId(CLICK_ID)).thenReturn(Optional.of(click(SALMA_ID, FIXED_NOW.minusSeconds(30))));
        when(profileApi.lockAdvertiserAndIsActive(SALMA_ID)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(CAMPAIGN_ID)).thenReturn(Optional.of(campaign(SALMA_ID, PayoutModel.CPC)));

        assertFailure(SALMA_ID, new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.SALE, null),
                HttpStatus.CONFLICT, "INCOMPATIBLE_CONVERSION_TYPE");
    }

    @Test
    @DisplayName("Déclaration d'une inscription (LEAD) sur une campagne CPL -> conversion créée")
    void shouldRegisterLeadConversionForCplCampaign() {
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA_ID, "LEAD-1001")).thenReturn(Optional.empty());
        when(clickRepository.findByClickId(CLICK_ID)).thenReturn(Optional.of(click(SALMA_ID, FIXED_NOW.minusSeconds(60))));
        when(profileApi.lockAdvertiserAndIsActive(SALMA_ID)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(CAMPAIGN_ID)).thenReturn(Optional.of(campaign(SALMA_ID, PayoutModel.CPL)));
        when(participationRepository.findById(PARTICIPATION_ID)).thenReturn(Optional.of(participation()));
        when(conversionRepository.save(any(Conversion.class))).thenAnswer(inv -> {
            Conversion c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        ConversionService.PostbackResult result = conversionService.register(
                SALMA_ID, new PostbackRequest(CLICK_ID, "LEAD-1001", ConversionType.LEAD, null)
        );

        assertThat(result.created()).isTrue();
        assertThat(result.response().type()).isEqualTo(ConversionType.LEAD);
        verify(conversionRepository).save(any(Conversion.class));
    }

    @Test
    @DisplayName("Déclaration sur campagne CPA_PERCENT sans montant de commande -> 400 ORDER_AMOUNT_REQUIRED")
    void shouldRejectMissingOrderAmountForCpaPercentCampaign() {
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA_ID, "CMD-PCT")).thenReturn(Optional.empty());
        when(clickRepository.findByClickId(CLICK_ID)).thenReturn(Optional.of(click(SALMA_ID, FIXED_NOW.minusSeconds(30))));
        when(profileApi.lockAdvertiserAndIsActive(SALMA_ID)).thenReturn(true);
        when(offerApi.lockCampaignForUpdate(CAMPAIGN_ID)).thenReturn(Optional.of(campaign(SALMA_ID, PayoutModel.CPA_PERCENT)));

        assertFailure(SALMA_ID, new PostbackRequest(CLICK_ID, "CMD-PCT", ConversionType.SALE, null),
                HttpStatus.BAD_REQUEST, "ORDER_AMOUNT_REQUIRED");
        verify(conversionRepository, never()).save(any());
    }

    private void assertFailure(Long advertiserId, PostbackRequest request, HttpStatus status, String code) {
        assertThatThrownBy(() -> conversionService.register(advertiserId, request))
                .isInstanceOf(ParticipationException.class)
                .satisfies(ex -> {
                    ParticipationException pe = (ParticipationException) ex;
                    assertThat(pe.getStatus()).isEqualTo(status);
                    assertThat(pe.getCode()).isEqualTo(code);
                });
    }

    private static Click click(Long advertiserId, Instant createdAt) {
        return new Click(PARTICIPATION_ID, CAMPAIGN_ID, advertiserId, "0".repeat(64), CLICK_ID, true, createdAt);
    }

    private static Participation participation() {
        Participation p = new Participation(AMINE_ID, CAMPAIGN_ID, "Code123456789012");
        p.setId(PARTICIPATION_ID);
        return p;
    }

    private static CampaignDto campaign(Long advertiserId, PayoutModel model) {
        return new CampaignDto(
                CAMPAIGN_ID, 1L, "Crème solaire", null, null,
                new BigDecimal("1000.00"), model, new BigDecimal("50.00"),
                CampaignStatus.ACTIVE, advertiserId, "https://brand.ma/solaire"
        );
    }
}
