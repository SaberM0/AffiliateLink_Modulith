package ma.youcode.affiliatelink.security.filter;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import ma.youcode.affiliatelink.common.CurrentUser;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.security.service.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock
    private JwtService jwtService;

    @Mock
    private UserDetailsService userDetailsService;

    @Mock
    private FilterChain filterChain;

    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        filter = new JwtAuthenticationFilter(jwtService, userDetailsService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Laisse passer la requête sans authentification si l'en-tête Authorization est absent")
    void shouldContinueChainWhenNoBearerHeader() throws Exception {
        // Given
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        // When
        filter.doFilterInternal(request, response, filterChain);

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(jwtService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    @DisplayName("Authentifie l'utilisateur dans SecurityContext si le JWT est valide et le compte actif")
    void shouldAuthenticateActiveUserWithValidJwt() throws Exception {
        // Given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();
        CurrentUser user = new CurrentUser(1L, "adv@brand.com", "hash", Role.ADVERTISER, true);

        when(jwtService.extractEmail("valid-jwt")).thenReturn("adv@brand.com");
        when(userDetailsService.loadUserByUsername("adv@brand.com")).thenReturn(user);
        when(jwtService.isTokenValid("valid-jwt", "adv@brand.com")).thenReturn(true);

        // When
        filter.doFilterInternal(request, response, filterChain);

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(user);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    @DisplayName("N'authentifie pas un utilisateur suspendu même avec un JWT valide")
    void shouldNotAuthenticateDisabledUser() throws Exception {
        // Given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();
        CurrentUser disabledUser = new CurrentUser(1L, "susp@brand.com", "hash", Role.ADVERTISER, false);

        when(jwtService.extractEmail("valid-jwt")).thenReturn("susp@brand.com");
        when(userDetailsService.loadUserByUsername("susp@brand.com")).thenReturn(disabledUser);

        // When
        filter.doFilterInternal(request, response, filterChain);

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }

    @Test
    @DisplayName("Nettoie SecurityContext si le token lève une JwtException")
    void shouldClearContextWhenJwtIsInvalid() throws Exception {
        // Given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer invalid-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(jwtService.extractEmail("invalid-jwt")).thenThrow(new JwtException("Expired"));

        // When
        filter.doFilterInternal(request, response, filterChain);

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }
}
