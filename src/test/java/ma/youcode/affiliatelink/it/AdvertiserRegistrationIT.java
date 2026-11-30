package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.profile.dto.request.CreateAdvertiserRequest;
import ma.youcode.affiliatelink.support.PostgresContainerSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdvertiserRegistrationIT extends PostgresContainerSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Inscription d'un advertiser puis consultation de son profil")
    void shouldRegisterAdvertiserThenConsultProfile() throws Exception {
        // Given
        String email = "adv-" + UUID.randomUUID() + "@brand.com";
        CreateAdvertiserRequest request = new CreateAdvertiserRequest(
                email, "Brand Consult", "Tech", "https://brand-consult.com"
        );

        // When
        MvcResult created = mockMvc.perform(post("/api/advertisers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.email").value(email))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // Then
        mockMvc.perform(get("/api/advertisers/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.companyName").value("Brand Consult"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @DisplayName("Double inscription avec le même email est refusée (409) sans second profil")
    void shouldRejectSecondRegistrationWithSameEmail() throws Exception {
        // Given
        String email = "dup-" + UUID.randomUUID() + "@brand.com";
        CreateAdvertiserRequest request = new CreateAdvertiserRequest(
                email, "Brand Dup", "Mode", "https://brand-dup.com"
        );
        mockMvc.perform(post("/api/advertisers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        // When / Then
        mockMvc.perform(post("/api/advertisers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.instance").value("/api/advertisers"));
    }
}
