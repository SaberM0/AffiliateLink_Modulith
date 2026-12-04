package ma.youcode.affiliatelink.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.youcode.affiliatelink.profile.dto.request.UpdateProfileStatusRequest;
import ma.youcode.affiliatelink.profile.entity.Admin;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.repository.AdminRepository;
import ma.youcode.affiliatelink.security.dto.request.LoginRequest;
import ma.youcode.affiliatelink.security.dto.request.RegisterAdvertiserRequest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

final class SecurityTestHelper {

    private SecurityTestHelper() {
    }

    static String createAdminAndGetToken(MockMvc mockMvc,
                                         ObjectMapper objectMapper,
                                         AdminRepository adminRepository,
                                         PasswordEncoder passwordEncoder) throws Exception {
        String email = "admin-" + UUID.randomUUID() + "@affiliatelink.ma";
        String rawPassword = "AdminPass-" + UUID.randomUUID();
        adminRepository.save(new Admin(email, passwordEncoder.encode(rawPassword)));
        return loginAndGetAccessToken(mockMvc, objectMapper, email, rawPassword);
    }

    static String loginAndGetAccessToken(MockMvc mockMvc,
                                         ObjectMapper objectMapper,
                                         String email,
                                         String rawPassword) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, rawPassword))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    static record RegisteredUser(Long id, String email, String rawPassword, String accessToken) {
    }

    static RegisteredUser registerActivateAndLoginAdvertiser(MockMvc mockMvc,
                                                             ObjectMapper objectMapper,
                                                             String adminToken,
                                                             String companyName) throws Exception {
        String email = "adv-" + UUID.randomUUID() + "@brand.com";
        String rawPassword = "AdvPass123!";
        RegisterAdvertiserRequest req = new RegisterAdvertiserRequest(
                email, rawPassword, companyName, "Tech", "https://brand.com"
        );
        MvcResult created = mockMvc.perform(post("/api/auth/register/advertiser")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(patch("/api/admin/profiles/" + id + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileStatusRequest(ProfileStatus.ACTIVE))))
                .andExpect(status().isNoContent());

        String token = loginAndGetAccessToken(mockMvc, objectMapper, email, rawPassword);
        return new RegisteredUser(id, email, rawPassword, token);
    }
}
