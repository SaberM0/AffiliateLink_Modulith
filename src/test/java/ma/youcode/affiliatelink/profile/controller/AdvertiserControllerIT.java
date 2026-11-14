package ma.youcode.affiliatelink.profile.controller;

import ma.youcode.affiliatelink.common.exception.EmailAlreadyExistsException;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.dto.response.AdvertiserResponse;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.service.AdvertiserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdvertiserController.class)
@Import(GlobalExceptionHandler.class)
class AdvertiserControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdvertiserService advertiserService;

    @Test
    @DisplayName("POST /api/advertisers -> 201 Created")
    void shouldReturn201WhenAdvertiserIsCreated() throws Exception {
        when(advertiserService.createAdvertiser(any())).thenReturn(new AdvertiserResponse(
                1L, "marketing@techcorp.io", ProfileStatus.PENDING, Instant.now(),
                "TechCorp", "Cloud", "https://techcorp.io"
        ));

        mockMvc.perform(post("/api/advertisers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "marketing@techcorp.io",
                                    "companyName": "TechCorp",
                                    "sector": "Cloud",
                                    "website": "https://techcorp.io"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @DisplayName("POST /api/advertisers -> 400 Bad Request avec ProblemDetail")
    void shouldReturn400ProblemDetailWhenPayloadIsInvalid() throws Exception {
        mockMvc.perform(post("/api/advertisers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "contact@valid.com",
                                    "companyName": "",
                                    "sector": "Tech",
                                    "website": "https://valid.com"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").exists())
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @DisplayName("GET /api/advertisers/{id} -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenAdvertiserDoesNotExist() throws Exception {
        when(advertiserService.getAdvertiserById(88888L))
                .thenThrow(new ResourceNotFoundException("Advertiser", 88888L));

        mockMvc.perform(get("/api/advertisers/88888"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").exists())
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("POST /api/advertisers -> 409 Conflict avec ProblemDetail")
    void shouldReturn409ProblemDetailWhenEmailAlreadyExists() throws Exception {
        when(advertiserService.createAdvertiser(any()))
                .thenThrow(new EmailAlreadyExistsException("shared@example.com"));

        mockMvc.perform(post("/api/advertisers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "shared@example.com",
                                    "companyName": "Dupont Enterprise",
                                    "sector": "Informatique",
                                    "website": "https://dupont.fr"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").exists())
                .andExpect(jsonPath("$.detail").exists());
    }
}
