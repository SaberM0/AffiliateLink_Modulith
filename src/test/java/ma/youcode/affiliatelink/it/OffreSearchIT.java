package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.profile.dto.request.CreateAdvertiserRequest;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

    @Test
    @DisplayName("Recherche paginée et triée des offres selon plusieurs critères")
    void shouldSearchPaginateAndSortOffresByCriteria() throws Exception {
        // Given : un advertiser actif avec 3 offres distinctes
        Long advertiserId = createActiveAdvertiser();
        String uniqueTag = "tag-" + UUID.randomUUID().toString().substring(0, 8);

        createOffre(advertiserId, "Alpha Laptop Pro", Niche.TECH, Set.of(uniqueTag, "Laptop"));
        createOffre(advertiserId, "Zeta Smartphone IA", Niche.TECH, Set.of(uniqueTag, "Mobile"));
        createOffre(advertiserId, "Beta Chaussures Sport", Niche.SPORT, Set.of("running"));

        // When / Then : recherche combinée avec pagination (taille 1) et tri décroissant sur title
        mockMvc.perform(get("/api/offres")
                        .param("niche", "TECH")
                        .param("advertiserId", advertiserId.toString())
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

    private Long createActiveAdvertiser() throws Exception {
        CreateAdvertiserRequest req = new CreateAdvertiserRequest(
                "search-" + UUID.randomUUID() + "@brand.com", "Brand Search", "Tech", "https://search.com"
        );
        MvcResult result = mockMvc.perform(post("/api/advertisers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        Long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(patch("/api/admin/profiles/" + id + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileStatusRequest(ProfileStatus.ACTIVE))))
                .andExpect(status().isNoContent());
        return id;
    }

    private void createOffre(Long advertiserId, String title, Niche niche, Set<String> tags) throws Exception {
        CreateOffreRequest req = new CreateOffreRequest(
                advertiserId, title, "Description de " + title, "https://offre.com", niche, tags
        );
        mockMvc.perform(post("/api/offres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());
    }
}
