package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import ma.youcode.affiliatelink.affiliate.internal.application.ParticipationException;
import ma.youcode.affiliatelink.affiliate.internal.application.TrackingService;
import ma.youcode.affiliatelink.common.PasswordEncoderConfig;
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
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RedirectionController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        AffiliateExceptionHandler.class,
        PasswordEncoderConfig.class
})
class RedirectionControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TrackingService trackingService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("GET /r/{code} sans authentification -> 302 avec aff_click_id dans Location")
    void shouldRedirectPubliclyWithClickId() throws Exception {
        UUID clickId = UUID.randomUUID();
        when(trackingService.registerClick(eq("CODE1234"), eq("203.0.113.5")))
                .thenReturn(new TrackingService.RedirectInfo("https://brand.ma/solaire", clickId));

        mockMvc.perform(get("/r/CODE1234")
                        .header("X-Forwarded-For", "203.0.113.5, 10.0.0.1"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "https://brand.ma/solaire?aff_click_id=" + clickId));
    }

    @Test
    @DisplayName("GET /r/{code} inconnu -> 404 ProblemDetail")
    void shouldReturn404WhenCodeUnknown() throws Exception {
        when(trackingService.registerClick(eq("UNKNOWN"), eq("127.0.0.1")))
                .thenThrow(new ParticipationException(HttpStatus.NOT_FOUND, "PARTICIPATION_NOT_FOUND",
                        "La participation demandée n'existe pas."));

        mockMvc.perform(get("/r/UNKNOWN")
                        .with(req -> {
                            req.setRemoteAddr("127.0.0.1");
                            return req;
                        }))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARTICIPATION_NOT_FOUND"));
    }
}
