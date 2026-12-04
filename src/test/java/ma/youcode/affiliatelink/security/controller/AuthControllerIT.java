package ma.youcode.affiliatelink.security.controller;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.PasswordEncoderConfig;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.EmailAlreadyExistsException;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.profile.PublisherDto;
import ma.youcode.affiliatelink.security.config.SecurityConfig;
import ma.youcode.affiliatelink.security.dto.response.AuthResponse;
import ma.youcode.affiliatelink.security.dto.response.RegisteredAdvertiserResponse;
import ma.youcode.affiliatelink.security.exception.InvalidTokenException;
import ma.youcode.affiliatelink.security.filter.JwtAuthenticationFilter;
import ma.youcode.affiliatelink.security.handler.ProblemDetailAccessDeniedHandler;
import ma.youcode.affiliatelink.security.handler.ProblemDetailAuthenticationEntryPoint;
import ma.youcode.affiliatelink.security.service.AuthService;
import ma.youcode.affiliatelink.security.service.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        PasswordEncoderConfig.class
})
class AuthControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @DisplayName("POST /api/auth/register/publisher -> 201 Created sans authentification")
    void shouldRegisterPublisherWithoutAuth() throws Exception {
        // Given
        when(authService.registerPublisher(any())).thenReturn(new PublisherDto(
                1L, "pub@test.com", "PENDING", Role.PUBLISHER, Instant.now(),
                "Sara", "Ali", Niche.TECH, "Bio", "Maroc"
        ));

        // When / Then
        mockMvc.perform(post("/api/auth/register/publisher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "pub@test.com",
                                    "password": "Password123!",
                                    "firstName": "Sara",
                                    "lastName": "Ali",
                                    "niche": "TECH",
                                    "bio": "Bio",
                                    "country": "Maroc"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/auth/register/advertiser -> 409 Conflict si email déjà utilisé")
    void shouldReturn409WhenEmailAlreadyExists() throws Exception {
        // Given
        when(authService.registerAdvertiser(any())).thenThrow(new EmailAlreadyExistsException());

        // When / Then
        mockMvc.perform(post("/api/auth/register/advertiser")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "dup@brand.com",
                                    "password": "Password123!",
                                    "companyName": "Brand",
                                    "sector": "Tech",
                                    "website": "https://brand.com"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("POST /api/auth/register/advertiser -> 201 Created")
    void shouldRegisterAdvertiser() throws Exception {
        // Given
        when(authService.registerAdvertiser(any())).thenReturn(new RegisteredAdvertiserResponse(
                2L, "adv@brand.com", "Brand", "Tech", "https://brand.com", "PENDING", Role.ADVERTISER
        ));

        // When / Then
        mockMvc.perform(post("/api/auth/register/advertiser")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "adv@brand.com",
                                    "password": "Password123!",
                                    "companyName": "Brand",
                                    "sector": "Tech",
                                    "website": "https://brand.com"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.role").value("ADVERTISER"));
    }

    @Test
    @DisplayName("POST /api/auth/login -> 200 OK avec accessToken et refreshToken")
    void shouldReturnTokensOnValidLogin() throws Exception {
        // Given
        when(authService.login(any())).thenReturn(
                new AuthResponse("access-jwt", "refresh-uuid", 900L, 1L, Role.ADVERTISER)
        );

        // When / Then
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "adv@brand.com",
                                    "password": "Password123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-jwt"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-uuid"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    @Test
    @DisplayName("POST /api/auth/login -> 401 ProblemDetail si compte non actif")
    void shouldReturn401WhenAccountDisabled() throws Exception {
        // Given
        when(authService.login(any())).thenThrow(new DisabledException("User is disabled"));

        // When / Then
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "pending@brand.com",
                                    "password": "Password123!"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("POST /api/auth/login -> 401 ProblemDetail si identifiants incorrects")
    void shouldReturn401WhenBadCredentials() throws Exception {
        // Given
        when(authService.login(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        // When / Then
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "adv@brand.com",
                                    "password": "wrong"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("POST /api/auth/refresh -> 401 ProblemDetail si refresh token invalide")
    void shouldReturn401WhenRefreshTokenInvalid() throws Exception {
        // Given
        when(authService.refresh(any())).thenThrow(new InvalidTokenException("Ce refresh token a été révoqué."));

        // When / Then
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\": \"revoked\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("POST /api/auth/logout -> 204 No Content")
    void shouldReturn204OnLogout() throws Exception {
        // Given
        doNothing().when(authService).logout(any());

        // When / Then
        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\": \"valid-rt\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("POST /api/auth/logout -> 401 si refresh token inconnu")
    void shouldReturn401WhenLogoutTokenInvalid() throws Exception {
        // Given
        doThrow(new InvalidTokenException("Refresh token invalide.")).when(authService).logout(any());

        // When / Then
        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\": \"unknown\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }
}
