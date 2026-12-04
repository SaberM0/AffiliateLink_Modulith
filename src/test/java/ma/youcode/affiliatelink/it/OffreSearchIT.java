package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.profile.repository.AdminRepository;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OffreSearchIT extends PostgresContainerSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Recherche paginée et triée des offres selon plusieurs critères")
    void shouldSearchPaginateAndSortOffresByCriteria() throws Exception {
        // Given
        String adminToken = SecurityTestHelper.createAdminAndGetToken(
                mockMvc, objectMapper, adminRepository, passwordEncoder
        );
        var advertiser = SecurityTestHelper.registerActivateAndLoginAdvertiser(
                mockMvc, objectMapper, adminToken, "Brand Search"
        );
        String uniqueTag = "tag-" + UUID.randomUUID().toString().substring(0, 8);

        createOffre(advertiser.id(), advertiser.accessToken(), "Alpha Laptop Pro", Niche.TECH, Set.of(uniqueTag, "Laptop"));
        createOffre(advertiser.id(), advertiser.accessToken(), "Zeta Smartphone IA", Niche.TECH, Set.of(uniqueTag, "Mobile"));
        createOffre(advertiser.id(), advertiser.accessToken(), "Beta Chaussures Sport", Niche.SPORT, Set.of("running"));

        // When / Then
        mockMvc.perform(get("/api/offres")
                        .header("Authorization", "Bearer " + advertiser.accessToken())
                        .param("niche", "TECH")
                        .param("advertiserId", advertiser.id().toString())
                        .param("tag", uniqueTag.toUpperCase())
                        .param("page", "0")
                        .param("size", "1")
                        .param("sort", "title,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.totalPages", is(2)))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title", is("Zeta Smartphone IA")));
    }

    private void createOffre(Long advertiserId, String token, String title, Niche niche, Set<String> tags) throws Exception {
        CreateOffreRequest req = new CreateOffreRequest(
                advertiserId, title, "Description de " + title, "https://offre.com", niche, tags
        );
        mockMvc.perform(post("/api/offres")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());
    }
}
