package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.repository.AdminRepository;
import ma.youcode.affiliatelink.security.dto.request.LoginRequest;
import ma.youcode.affiliatelink.security.dto.request.RefreshTokenRequest;
import ma.youcode.affiliatelink.security.dto.request.RegisterPublisherRequest;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityAuthFlowIT extends PostgresContainerSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Flux complet : compte PENDING refusé, activation -> login JWT -> refresh rotation -> logout -> suspension")
    void shouldEnforceFullAuthenticationRefreshLogoutAndSuspensionLifecycle() throws Exception {
        // Given : un admin et un nouveau publisher en statut PENDING
        String adminToken = SecurityTestHelper.createAdminAndGetToken(
                mockMvc, objectMapper, adminRepository, passwordEncoder
        );
        String email = "pub-" + UUID.randomUUID() + "@test.com";
        String rawPassword = "StrongPassword123!";
        RegisterPublisherRequest registerReq = new RegisterPublisherRequest(
                email, rawPassword, "Amina", "Benali", Niche.TECH, "Bio", "Maroc"
        );

        MvcResult regResult = mockMvc.perform(post("/api/auth/register/publisher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        Long publisherId = objectMapper.readTree(regResult.getResponse().getContentAsString()).get("id").asLong();

        // When / Then : un compte PENDING n'obtient pas de token (401)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, rawPassword))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Given : l'admin active le publisher
        mockMvc.perform(patch("/api/admin/profiles/" + publisherId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileStatusRequest(ProfileStatus.ACTIVE))))
                .andExpect(status().isNoContent());

        // When : connexion réussie
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, rawPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.role").value("PUBLISHER"))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asText();
        String refreshToken = loginJson.get("refreshToken").asText();

        // Then : accès refusé sans token (401) ou avec token altéré (401), autorisé avec JWT valide (200)
        mockMvc.perform(get("/api/offres"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/offres")
                        .header("Authorization", "Bearer " + accessToken + "tampered"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/offres")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        // When : renouvellement de session avec rotation du refresh token
        MvcResult refreshRes = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode refreshJson = objectMapper.readTree(refreshRes.getResponse().getContentAsString());
        String rotatedAccessToken = refreshJson.get("accessToken").asText();
        String rotatedRefreshToken = refreshJson.get("refreshToken").asText();
        assertThat(rotatedRefreshToken).isNotEqualTo(refreshToken);

        // L'ancien refresh token révoqué par la rotation est refusé (401)
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isUnauthorized());

        // When : déconnexion révoque le nouveau refresh token
        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(rotatedRefreshToken))))
                .andExpect(status().isNoContent());

        // Then : impossible de réutiliser le refresh token après logout
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(rotatedRefreshToken))))
                .andExpect(status().isUnauthorized());

        // When : l'admin suspend le compte -> le access token existant est immédiatement rejeté (401)
        mockMvc.perform(patch("/api/admin/profiles/" + publisherId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileStatusRequest(ProfileStatus.SUSPENDED))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/offres")
                        .header("Authorization", "Bearer " + rotatedAccessToken))
                .andExpect(status().isUnauthorized());
    }
}
