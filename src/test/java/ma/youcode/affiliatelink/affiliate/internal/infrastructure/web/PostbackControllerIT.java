package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.api.ConversionType;
import ma.youcode.affiliatelink.affiliate.internal.application.AffiliateProperties;
import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ConversionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import ma.youcode.affiliatelink.offer.entity.PayoutModel;
import ma.youcode.affiliatelink.profile.ProfileApi;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostbackControllerIT.PostbackRateLimiterTestConfiguration.class)
class PostbackControllerIT extends PostgresContainerSupport {

    private static final Instant RATE_LIMIT_START = Instant.parse("2026-12-16T10:00:00Z");
    private static final CurrentUser SALMA = new CurrentUser(10L, "salma@brand.ma", "pw", Role.ADVERTISER, true);
    private static final CurrentUser KARIM = new CurrentUser(20L, "karim@brand.ma", "pw", Role.ADVERTISER, true);
    private static final CurrentUser AMINE = new CurrentUser(30L, "amine@pub.ma", "pw", Role.PUBLISHER, true);

    @MockitoBean
    private OfferApi offerApi;

    @MockitoBean
    private ProfileApi profileApi;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MutableClock rateLimitClock;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private ClickRepository clickRepository;

    @Autowired
    private ConversionRepository conversionRepository;

    @Autowired
    private CommissionRepository commissionRepository;

    @Autowired
    private CampaignBudgetRepository campaignBudgetRepository;

    @BeforeEach
    void clean() {
        rateLimitClock.advance(Duration.ofSeconds(61));
        commissionRepository.deleteAll();
        conversionRepository.deleteAll();
        clickRepository.deleteAll();
        participationRepository.deleteAll();
        campaignBudgetRepository.deleteAll();
    }

    @Test
    @DisplayName("Scénarios 3.1 & 3.2 : déclaration de vente puis ré-envoi idempotent")
    void shouldCreateConversionAndHandleIdempotentReplay() throws Exception {
        Participation participation = participationRepository.save(new Participation(30L, 1L, "SALMA12345678901"));
        UUID clickId = UUID.randomUUID();
        clickRepository.save(new Click(
                participation.getId(), 1L, 10L, "0".repeat(64), clickId, true, Instant.now()
        ));
        mockCampaign(1L, 10L, PayoutModel.CPA_FIXED);

        PostbackRequest request = new PostbackRequest(clickId, "CMD-1001", ConversionType.SALE, null);

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value("CMD-1001"));

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value("CMD-1001"));

        assertThat(conversionRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Postback inédit d'un advertiser suspendu -> 409 sans réservation ni écriture")
    void shouldRejectNewPostbackForSuspendedAdvertiser() throws Exception {
        Participation participation = participationRepository.save(new Participation(30L, 1L, "SUSPEND123456789"));
        UUID clickId = UUID.randomUUID();
        clickRepository.save(new Click(
                participation.getId(), 1L, SALMA.profileId(), "0".repeat(64), clickId, true, Instant.now()
        ));
        mockCampaign(1L, SALMA.profileId(), PayoutModel.CPA_FIXED);
        when(profileApi.lockAdvertiserAndIsActive(SALMA.profileId())).thenReturn(false);

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PostbackRequest(clickId, "CMD-SUSPENDED", ConversionType.SALE, null)
                        )))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ADVERTISER_NOT_ACTIVE"));

        assertThat(conversionRepository.count()).isZero();
        assertThat(commissionRepository.count()).isZero();
        assertThat(campaignBudgetRepository.count()).isZero();
    }

    @Test
    @DisplayName("Postback inédit sur campagne arrêtée -> 409 sans réservation ni écriture")
    void shouldRejectNewPostbackForInactiveCampaign() throws Exception {
        Participation participation = participationRepository.save(new Participation(30L, 1L, "PAUSED1234567890"));
        UUID clickId = UUID.randomUUID();
        clickRepository.save(new Click(
                participation.getId(), 1L, SALMA.profileId(), "0".repeat(64), clickId, true, Instant.now()
        ));
        mockCampaign(1L, SALMA.profileId(), PayoutModel.CPA_FIXED, CampaignStatus.ARCHIVED);
        when(profileApi.lockAdvertiserAndIsActive(SALMA.profileId())).thenReturn(true);

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PostbackRequest(clickId, "CMD-ARCHIVED", ConversionType.SALE, null)
                        )))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAMPAIGN_NOT_ACTIVE"));

        assertThat(conversionRepository.count()).isZero();
        assertThat(commissionRepository.count()).isZero();
        assertThat(campaignBudgetRepository.count()).isZero();
    }

    @Test
    @DisplayName("Replay après suspension conserve 200 sans demander un verrou de statut")
    void shouldReturnExistingConversionAfterAdvertiserSuspension() throws Exception {
        Participation participation = participationRepository.save(new Participation(30L, 1L, "REPLAY1234567890"));
        UUID clickId = UUID.randomUUID();
        clickRepository.save(new Click(
                participation.getId(), 1L, SALMA.profileId(), "0".repeat(64), clickId, true, Instant.now()
        ));
        mockCampaign(1L, SALMA.profileId(), PayoutModel.CPA_FIXED);
        PostbackRequest request = new PostbackRequest(clickId, "CMD-REPLAY-SUSPEND", ConversionType.SALE, null);
        when(profileApi.lockAdvertiserAndIsActive(SALMA.profileId())).thenReturn(true);

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        when(profileApi.lockAdvertiserAndIsActive(SALMA.profileId())).thenReturn(false);
        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        assertThat(conversionRepository.count()).isEqualTo(1);
        assertThat(commissionRepository.count()).isEqualTo(1);
        assertThat(campaignBudgetRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("US7 : cinq replays autorisés, sixième refusé, quotas advertiser isolés et fenêtre expirée")
    void shouldRateLimitIdempotentPostbacksPerAdvertiser() throws Exception {
        Participation salmaParticipation = participationRepository.save(
                new Participation(30L, 1L, "SALMARATE000001")
        );
        UUID salmaClickId = UUID.randomUUID();
        clickRepository.save(new Click(
                salmaParticipation.getId(), 1L, SALMA.profileId(), "0".repeat(64),
                salmaClickId, true, Instant.now()
        ));
        mockCampaign(1L, SALMA.profileId(), PayoutModel.CPA_FIXED);

        Participation karimParticipation = participationRepository.save(
                new Participation(30L, 2L, "KARIMRATE000001")
        );
        UUID karimClickId = UUID.randomUUID();
        clickRepository.save(new Click(
                karimParticipation.getId(), 2L, KARIM.profileId(), "0".repeat(64),
                karimClickId, true, Instant.now()
        ));
        mockCampaign(2L, KARIM.profileId(), PayoutModel.CPA_FIXED);

        PostbackRequest salmaRequest = new PostbackRequest(
                salmaClickId, "CMD-US7-SALMA", ConversionType.SALE, null
        );
        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(salmaRequest)))
                .andExpect(status().isCreated());

        assertThat(conversionRepository.count()).isEqualTo(1);
        rateLimitClock.advance(Duration.ofSeconds(60));

        for (int request = 0; request < 5; request++) {
            mockMvc.perform(post("/api/v1/postbacks")
                            .with(user(SALMA))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(salmaRequest)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.orderId").value("CMD-US7-SALMA"));
        }

        assertThat(conversionRepository.count()).isEqualTo(1);

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(salmaRequest)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "60"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.title").value("Too Many Requests"))
                .andExpect(jsonPath("$.detail").value("La limite de déclarations par minute est atteinte."))
                .andExpect(jsonPath("$.instance").value("/api/v1/postbacks"))
                .andExpect(jsonPath("$.code").value("POSTBACK_RATE_LIMIT_EXCEEDED"));

        assertThat(conversionRepository.count()).isEqualTo(1);

        PostbackRequest karimRequest = new PostbackRequest(
                karimClickId, "CMD-US7-KARIM", ConversionType.SALE, null
        );
        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(KARIM))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(karimRequest)))
                .andExpect(status().isCreated());

        rateLimitClock.advance(Duration.ofSeconds(60));
        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(salmaRequest)))
                .andExpect(status().isOk());

        assertThat(conversionRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("Scénario 3.3 : contrôles de propriété, fenêtre 30 jours, type et rôle")
    void shouldEnforceAllPostbackRejectionRules() throws Exception {
        Participation pSalma = participationRepository.save(new Participation(30L, 1L, "SALMA12345678902"));
        Participation pKarim = participationRepository.save(new Participation(30L, 2L, "KARIM12345678902"));

        UUID salmaRecentClick = UUID.randomUUID();
        UUID salmaOldClick = UUID.randomUUID();
        UUID karimClick = UUID.randomUUID();

        clickRepository.save(new Click(pSalma.getId(), 1L, 10L, "0".repeat(64), salmaRecentClick, true, Instant.now()));
        clickRepository.save(new Click(pSalma.getId(), 1L, 10L, "0".repeat(64), salmaOldClick, true, Instant.now().minus(31, ChronoUnit.DAYS)));
        clickRepository.save(new Click(pKarim.getId(), 2L, 20L, "0".repeat(64), karimClick, true, Instant.now()));

        mockCampaign(1L, 10L, PayoutModel.CPA_FIXED);
        mockCampaign(2L, 20L, PayoutModel.CPA_FIXED);

        mockMvc.perform(post("/api/v1/postbacks").with(user(SALMA)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(UUID.randomUUID(), "CMD-404", ConversionType.SALE, null))))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/postbacks").with(user(SALMA)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(karimClick, "CMD-403", ConversionType.SALE, null))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/postbacks").with(user(SALMA)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(salmaOldClick, "CMD-OLD", ConversionType.SALE, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ATTRIBUTION_WINDOW_EXPIRED"));

        mockMvc.perform(post("/api/v1/postbacks").with(user(SALMA)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(salmaRecentClick, "CMD-TYPE", ConversionType.LEAD, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INCOMPATIBLE_CONVERSION_TYPE"));

        mockMvc.perform(post("/api/v1/postbacks").with(user(AMINE)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(salmaRecentClick, "CMD-PUB", ConversionType.SALE, null))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/postbacks").with(user(KARIM)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PostbackRequest(karimClick, "CMD-KARIM", ConversionType.SALE, null))))
                .andExpect(status().isCreated());

        assertThat(conversionRepository.count()).isEqualTo(1);
    }

    private void mockCampaign(Long campaignId, Long advertiserId, PayoutModel model) {
        mockCampaign(campaignId, advertiserId, model, CampaignStatus.ACTIVE);
    }

    private void mockCampaign(Long campaignId, Long advertiserId, PayoutModel model, CampaignStatus status) {
        CampaignDto campaign = new CampaignDto(
                campaignId, 1L, "Campagne", null, null,
                new BigDecimal("1000"), model, new BigDecimal("50"),
                status, advertiserId, "https://brand.ma"
        );
        when(offerApi.getCampaign(campaignId)).thenReturn(Optional.of(campaign));
        when(offerApi.lockCampaignForUpdate(campaignId)).thenReturn(Optional.of(campaign));
        when(profileApi.lockAdvertiserAndIsActive(advertiserId)).thenReturn(true);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class PostbackRateLimiterTestConfiguration {

        @Bean
        MutableClock rateLimitTestClock() {
            return new MutableClock(RATE_LIMIT_START);
        }

        @Bean
        @Primary
        PostbackRateLimiter testPostbackRateLimiter(AffiliateProperties properties, MutableClock clock) {
            return new PostbackRateLimiter(properties.getPostback().getMaxRequestsPerMinute(), clock);
        }
    }

    static final class MutableClock extends Clock {

        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            if (!ZoneOffset.UTC.equals(zone)) {
                throw new UnsupportedOperationException("MutableClock ne prend en charge que UTC.");
            }
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }
    }
}
