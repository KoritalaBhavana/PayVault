package com.payvault.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.payvault.auth.client.UserServiceClient;
import com.payvault.auth.entity.User;
import com.payvault.auth.dto.UserProfileProvisionRequest;
import com.payvault.auth.repository.UserRepository;
import com.payvault.auth.service.JwtService;

import feign.FeignException;
import feign.Request;
import feign.Response;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@TestPropertySource(properties = "payvault.internal.token=test-internal-token")
class AuthRegistrationIntegrationTests {

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("payvault.jwt.secret", JwtTestSecret::value);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private UserServiceClient userServiceClient;

    @Test
    void registrationFailureRollsBackAuthAccount() throws Exception {
        String email = "registration-failure-" + UUID.randomUUID() + "@example.test";
        Request request = Request.create(
                Request.HttpMethod.POST,
                "http://user-service/api/users/internal",
                Map.of(),
                null,
                StandardCharsets.UTF_8);
        FeignException failure = FeignException.errorStatus(
                "UserServiceClient#provisionProfile",
                Response.builder().status(503).request(request).build());
        doThrow(failure).when(userServiceClient).provisionProfile(
                any(UserProfileProvisionRequest.class), anyString());

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Registration Failure",
                                  "email":"%s",
                                  "password":"StrongPassword123!"
                                }
                                """.formatted(email)))
                .andExpect(status().isServiceUnavailable());

        assertThat(userRepository.findByEmailIgnoreCase(email)).isEmpty();
    }

    @Test
    void registrationDuplicateAndLoginUseBcryptAndReturnAuthJwt() throws Exception {
        String email = "login-" + UUID.randomUUID() + "@example.test";
        String password = "StrongPassword123!";
        String signup = """
                {
                  "fullName":"Login Test",
                  "email":"%s",
                  "password":"%s",
                  "phoneNumber":"+15551234567"
                }
                """.formatted(email, password);

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signup))
                .andExpect(status().isOk());

        User stored = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(stored.getPassword()).startsWith("$2");
        assertThat(new BCryptPasswordEncoder().matches(password, stored.getPassword()))
                .isTrue();
        verify(userServiceClient).provisionProfile(
                any(UserProfileProvisionRequest.class), anyString());

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signup))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"incorrect"}
                                """.formatted(email)))
                .andExpect(status().isBadRequest());

        String login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.password").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();
        com.fasterxml.jackson.databind.JsonNode body =
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(login);
        String token = body.get("token").asText();

        assertThat(jwtService.isTokenValid(token)).isTrue();
        assertThat(jwtService.extractUsername(token)).isEqualTo(email);
        assertThat(jwtService.extractUserId(token)).isEqualTo(stored.getId());
    }

    @Test
    void signupRejectsMalformedRequestValidation() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"","email":"not-an-email","password":"short"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
