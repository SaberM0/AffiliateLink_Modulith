package ma.youcode.affiliatelink.profile.controller;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.exception.EmailAlreadyExistsException;
import ma.youcode.affiliatelink.common.exception.GlobalExceptionHandler;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.profile.dto.response.PublisherResponse;
import ma.youcode.affiliatelink.profile.entity.ProfileStatus;
import ma.youcode.affiliatelink.profile.service.PublisherService;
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

@WebMvcTest(PublisherController.class)
@Import(GlobalExceptionHandler.class)
class PublisherControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PublisherService publisherService;

    @Test
    @DisplayName("POST /api/publishers -> 201 Created")
    void shouldReturn201WhenPublisherIsCreated() throws Exception {
        when(publisherService.createPublisher(any())).thenReturn(new PublisherResponse(
                1L, "sarah.creator@example.com", ProfileStatus.PENDING, Instant.now(),
                "Sarah", "Connor", Niche.TECH, "Bio", "France"
        ));

        mockMvc.perform(post("/api/publishers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "sarah.creator@example.com",
                                    "firstName": "Sarah",
                                    "lastName": "Connor",
                                    "niche": "TECH",
                                    "bio": "Bio",
                                    "country": "France"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @DisplayName("POST /api/publishers -> 400 Bad Request avec ProblemDetail")
    void shouldReturn400ProblemDetailWhenPayloadIsInvalid() throws Exception {
        mockMvc.perform(post("/api/publishers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "ceci-n-est-pas-un-email",
                                    "firstName": "",
                                    "lastName": "Connor",
                                    "niche": "TECH",
                                    "bio": "Bio",
                                    "country": "France"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @DisplayName("GET /api/publishers/{id} -> 404 Not Found avec ProblemDetail")
    void shouldReturn404ProblemDetailWhenPublisherDoesNotExist() throws Exception {
        when(publisherService.getPublisherById(99999L))
                .thenThrow(new ResourceNotFoundException("Publisher", 99999L));

        mockMvc.perform(get("/api/publishers/99999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @DisplayName("POST /api/publishers -> 409 Conflict avec ProblemDetail")
    void shouldReturn409ProblemDetailWhenEmailAlreadyExists() throws Exception {
        when(publisherService.createPublisher(any()))
                .thenThrow(new EmailAlreadyExistsException("duplicate@example.com"));

        mockMvc.perform(post("/api/publishers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "duplicate@example.com",
                                    "firstName": "Autre",
                                    "lastName": "Personne",
                                    "niche": "FOOD",
                                    "bio": "Cuisine",
                                    "country": "Belgique"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").exists());
    }
}
