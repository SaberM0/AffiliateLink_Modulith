package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackingServiceTest {

    private static final UUID PARTICIPATION_ID = UUID.randomUUID();

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private ClickRepository clickRepository;

    @Mock
    private OfferApi offerApi;

    private TrackingService trackingService;

    @BeforeEach
    void setUp() {
        AffiliateProperties properties = new AffiliateProperties();
        properties.setIpPepper("test-pepper");
        trackingService = new TrackingService(participationRepository, clickRepository, offerApi, properties);
    }

    @Test
    void shouldRegisterBillableClickWithPepperedIpHash() throws Exception {
        Participation participation = participation();
        when(participationRepository.findByAffiliateCode("affiliate-code"))
                .thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(42L)).thenReturn(Optional.of(campaign(CampaignStatus.ACTIVE)));
        when(clickRepository.findFirstByParticipationIdAndIpHashAndCreatedAtAfter(
                any(), any(), any()
        )).thenReturn(Optional.empty());
        when(clickRepository.save(any(Click.class))).thenAnswer(invocation -> invocation.getArgument(0));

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
        assertThat(click.getCreatedAt()).isNotNull();
    }

    @Test
    void shouldMarkClickNonBillableWhenRecentClickExists() {
        Participation participation = participation();
        when(participationRepository.findByAffiliateCode("affiliate-code"))
                .thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(42L)).thenReturn(Optional.of(campaign(CampaignStatus.ACTIVE)));
        when(clickRepository.findFirstByParticipationIdAndIpHashAndCreatedAtAfter(
                any(), any(), any()
        )).thenReturn(Optional.of(new Click(
                UUID.randomUUID(),
                PARTICIPATION_ID,
                42L,
                9L,
                "0".repeat(64),
                UUID.randomUUID(),
                false,
                Instant.now().minusSeconds(1)
        )));
        when(clickRepository.save(any(Click.class))).thenAnswer(invocation -> invocation.getArgument(0));

        trackingService.registerClick("affiliate-code", "203.0.113.5");

        ArgumentCaptor<Click> clickCaptor = ArgumentCaptor.forClass(Click.class);
        verify(clickRepository).save(clickCaptor.capture());
        assertThat(clickCaptor.getValue().isBillable()).isFalse();
    }

    @Test
    void shouldReturnNotFoundWhenParticipationDoesNotExist() {
        when(participationRepository.findByAffiliateCode("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> trackingService.registerClick("missing", "203.0.113.5"))
                .isInstanceOf(ParticipationException.class)
                .satisfies(exception -> {
                    ParticipationException participationException = (ParticipationException) exception;
                    assertThat(participationException.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(participationException.getCode()).isEqualTo("PARTICIPATION_NOT_FOUND");
                });

        verify(offerApi, never()).getCampaign(any());
        verify(clickRepository, never()).save(any());
    }

    private static Participation participation() {
        Participation participation = new Participation(7L, 42L, "affiliate-code");
        participation.setId(PARTICIPATION_ID);
        return participation;
    }

    private static CampaignDto campaign(CampaignStatus status) {
        return new CampaignDto(
                42L,
                10L,
                "Campaign",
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
