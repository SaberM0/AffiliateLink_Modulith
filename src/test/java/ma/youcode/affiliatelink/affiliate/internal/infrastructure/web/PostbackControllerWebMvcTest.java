package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.affiliate.api.ConversionResponse;
import ma.youcode.affiliatelink.affiliate.api.ConversionType;
import ma.youcode.affiliatelink.affiliate.internal.application.ConversionService;
import ma.youcode.affiliatelink.affiliate.internal.application.ParticipationException;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.PasswordEncoderConfig;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.security.config.SecurityConfig;
import ma.youcode.affiliatelink.security.filter.JwtAuthenticationFilter;
import ma.youcode.affiliatelink.security.handler.ProblemDetailAccessDeniedHandler;
import ma.youcode.affiliatelink.security.handler.ProblemDetailAuthenticationEntryPoint;
import ma.youcode.affiliatelink.security.service.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PostbackController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        AffiliateExceptionHandler.class,
        PasswordEncoderConfig.class
})
class PostbackControllerWebMvcTest {

    private static final CurrentUser ADVERTISER_SALMA =
            new CurrentUser(20L, "salma@brand.com", "pw", Role.ADVERTISER, true);
    private static final CurrentUser PUBLISHER_AMINE =
            new CurrentUser(10L, "amine@test.com", "pw", Role.PUBLISHER, true);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ConversionService conversionService;

    @MockitoBean
    private PostbackRateLimiter postbackRateLimiter;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("Scénario 3.1 : Salma déclare une vente -> 201 Created")
    void shouldReturn201OnNewConversion() throws Exception {
        UUID clickId = UUID.randomUUID();
        UUID conversionId = UUID.randomUUID();
        ConversionResponse response = new ConversionResponse(
                conversionId, clickId, 1L, UUID.randomUUID(), "CMD-1001", ConversionType.SALE, Instant.now()
        );
        when(conversionService.register(eq(20L), any(PostbackRequest.class)))
                .thenReturn(new ConversionService.PostbackResult(response, true));

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PostbackRequest(clickId, "CMD-1001", ConversionType.SALE, null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.conversionId").value(conversionId.toString()))
                .andExpect(jsonPath("$.orderId").value("CMD-1001"));

        verify(postbackRateLimiter).checkAndRecord(eq(20L));
    }

    @Test
    @DisplayName("Scénario 3.2 : déclaration renvoyée -> 200 OK (idempotence)")
    void shouldReturn200OnIdempotentReplay() throws Exception {
        UUID clickId = UUID.randomUUID();
        UUID conversionId = UUID.randomUUID();
        ConversionResponse response = new ConversionResponse(
                conversionId, clickId, 1L, UUID.randomUUID(), "CMD-1001", ConversionType.SALE, Instant.now()
        );
        when(conversionService.register(eq(20L), any(PostbackRequest.class)))
                .thenReturn(new ConversionService.PostbackResult(response, false));

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PostbackRequest(clickId, "CMD-1001", ConversionType.SALE, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversionId").value(conversionId.toString()));

        verify(postbackRateLimiter).checkAndRecord(eq(20L));
    }

    @Test
    @DisplayName("Limite dépassée -> 429 ProblemDetail avec Retry-After, sans appel métier")
    void shouldReturn429AndSkipConversionServiceWhenRateLimitExceeded() throws Exception {
        doThrow(new PostbackRateLimitExceededException(Duration.ofMillis(58_750)))
                .when(postbackRateLimiter).checkAndRecord(20L);

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PostbackRequest(UUID.randomUUID(), "CMD-LIMIT", ConversionType.SALE, null))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "59"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.title").value("Too Many Requests"))
                .andExpect(jsonPath("$.detail").value("La limite de déclarations par minute est atteinte."))
                .andExpect(jsonPath("$.instance").value("/api/v1/postbacks"))
                .andExpect(jsonPath("$.code").value("POSTBACK_RATE_LIMIT_EXCEEDED"));

        verify(postbackRateLimiter).checkAndRecord(eq(20L));
        verify(conversionService, never()).register(eq(20L), any(PostbackRequest.class));
    }

    @Test
    @DisplayName("Erreur de validation -> 400 sans consommer le quota")
    void shouldNotConsumeQuotaWhenRequestValidationFails() throws Exception {
        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PostbackRequest(UUID.randomUUID(), " ", ConversionType.SALE, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(postbackRateLimiter, never()).checkAndRecord(20L);
        verify(conversionService, never()).register(eq(20L), any(PostbackRequest.class));
    }

    @Test
    @DisplayName("Scénario 3.3 #5 : Amine (PUBLISHER) tente de déclarer -> 403 Forbidden")
    void shouldRejectPublisherRole() throws Exception {
        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(PUBLISHER_AMINE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PostbackRequest(UUID.randomUUID(), "CMD-1001", ConversionType.SALE, null))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Requête non authentifiée -> 401 Unauthorized")
    void shouldRejectUnauthenticated() throws Exception {
        mockMvc.perform(post("/api/v1/postbacks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PostbackRequest(UUID.randomUUID(), "CMD-1001", ConversionType.SALE, null))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Scénario 3.3 #1 : clic inconnu -> 404 CLICK_NOT_FOUND")
    void shouldReturn404WhenClickNotFound() throws Exception {
        when(conversionService.register(eq(20L), any(PostbackRequest.class)))
                .thenThrow(new ParticipationException(HttpStatus.NOT_FOUND, "CLICK_NOT_FOUND", "Le clic demandé n'existe pas."));

        mockMvc.perform(post("/api/v1/postbacks")
                        .with(user(ADVERTISER_SALMA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PostbackRequest(UUID.randomUUID(), "CMD-1001", ConversionType.SALE, null))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLICK_NOT_FOUND"));
    }
}
