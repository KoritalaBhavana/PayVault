package com.payvault.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Date;
import java.util.concurrent.ThreadLocalRandom;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payvault.user.dto.UserProfileRequest;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "payvault.admin.emails=admin@example.test",
        "payvault.internal.token=test-internal-token"
})
class UserProfileIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("payvault.jwt.secret", JwtTestSecret::value);
    }

    @Test
    void actuatorHealthIsPublicAndDoesNotExposeHealthDetails() throws Exception {
        String response = mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode health = objectMapper.readTree(response);

        assertThat(health.path("status").asText()).isEqualTo("UP");
        assertThat(health.has("components")).isFalse();

        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanCreateAndListAndOwnerCanReadUpdateAndDeactivateProfile()
            throws Exception {
        long userId = uniqueId();
        String adminToken = token("admin@example.test", uniqueId());
        String ownerToken = token("owner@example.test", userId);

        mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profile(
                                userId, "A User", "a" + userId + "@example.test"))))
                .andExpect(status().isCreated());

        String me = mockMvc.perform(get("/api/users/me")
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(me).get("userId").asLong())
                .isEqualTo(userId);

        String ownProfile = mockMvc.perform(get("/api/users/" + userId)
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(ownProfile).get("userId").asLong())
                .isEqualTo(userId);

        mockMvc.perform(get("/api/users")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/users/" + userId)
                        .header("Authorization", bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Updated Name","phoneNumber":"+15551234567"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/users/" + userId)
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isNoContent());

        String deactivated = mockMvc.perform(get("/api/users/" + userId)
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(deactivated).get("active").asBoolean())
                .isFalse();
    }

    @Test
    void rejectsUnauthenticatedAndNonOwnerRequests() throws Exception {
        long userId = uniqueId();
        String adminToken = token("admin@example.test", uniqueId());

        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", bearer(expiredToken(
                                "user@example.test", uniqueId()))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(token("user@example.test", uniqueId())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profile(
                                userId, "A User", "b" + userId + "@example.test"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profile(
                                userId, "A User", "b" + userId + "@example.test"))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/users/" + userId)
                        .header("Authorization", bearer(token(
                                "other@example.test", uniqueId()))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users")
                        .header("Authorization", bearer(token(
                                "user@example.test", uniqueId()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerCanUpdateAndDeactivateThroughMeRoutes() throws Exception {
        long userId = uniqueId();
        String email = "me-route" + userId + "@example.test";
        String ownerToken = token(email, userId);

        mockMvc.perform(post("/api/users/internal")
                        .header("X-Internal-Token", "test-internal-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profile(
                                userId, "Before Update", email))))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"After Update","phoneNumber":"+15551234567"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/users/me")
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isNoContent());

        String profile = mockMvc.perform(get("/api/users/me")
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(profile).get("active").asBoolean())
                .isFalse();
    }

    @Test
    void rejectsDuplicateEmailsAndInvalidProfileData() throws Exception {
        long firstId = uniqueId();
        long secondId = uniqueId();
        String adminToken = token("admin@example.test", uniqueId());
        String email = "duplicate" + firstId + "@example.test";

        mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profile(
                                firstId, "First User", email))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profile(
                                secondId, "Second User", email.toUpperCase()))))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":-1,"fullName":"","email":"not-an-email"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void internalProvisioningRequiresTokenAndIsIdempotent() throws Exception {
        long userId = uniqueId();
        String request = objectMapper.writeValueAsString(profile(
                userId, "Internal User", "internal" + userId + "@example.test"));

        mockMvc.perform(post("/api/users/internal")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/users/internal")
                        .header("X-Internal-Token", "test-internal-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/users/internal")
                        .header("X-Internal-Token", "test-internal-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk());

        String response = mockMvc.perform(get("/api/users/" + userId)
                        .header("Authorization", bearer(token(
                                "internal@example.test", userId))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        assertThat(node.get("userId").asLong()).isEqualTo(userId);
        assertThat(node.get("active").asBoolean()).isTrue();
    }

    @Test
    void internalStatusEndpointRequiresTokenAndReportsCurrentState() throws Exception {
        long userId = uniqueId();
        String email = "status" + userId + "@example.test";
        String profile = objectMapper.writeValueAsString(
                profile(userId, "Status User", email));

        mockMvc.perform(get("/api/users/internal/{userId}/status", userId))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/internal/{userId}/status", userId)
                        .header("X-Internal-Token", "test-internal-token"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/users/internal/{userId}/status", userId)
                        .header("X-Internal-Token", "wrong-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/users/internal")
                        .header("X-Internal-Token", "test-internal-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profile))
                .andExpect(status().isOk());

        String activeStatus = mockMvc.perform(
                        get("/api/users/internal/{userId}/status", userId)
                                .header("X-Internal-Token", "test-internal-token"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode activeNode = objectMapper.readTree(activeStatus);
        assertThat(activeNode.get("userId").asLong()).isEqualTo(userId);
        assertThat(activeNode.get("active").asBoolean()).isTrue();

        mockMvc.perform(delete("/api/users/{userId}", userId)
                        .header("Authorization", bearer(token(email, userId))))
                .andExpect(status().isNoContent());

        String deactivatedStatus = mockMvc.perform(
                        get("/api/users/internal/{userId}/status", userId)
                                .header("X-Internal-Token", "test-internal-token"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(deactivatedStatus).get("active").asBoolean())
                .isFalse();
    }

    @Test
    void missingAndDeactivatedProfilesReturnNotFoundAndConflict() throws Exception {
        long userId = uniqueId();
        String email = "inactive" + userId + "@example.test";
        String ownerToken = token(email, userId);
        String profileJson = objectMapper.writeValueAsString(
                profile(userId, "Inactive User", email));

        mockMvc.perform(post("/api/users/internal")
                        .header("X-Internal-Token", "test-internal-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profileJson))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/users/internal")
                        .header("X-Internal-Token", "wrong-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profileJson))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/" + userId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/users/" + userId)
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(put("/api/users/" + userId)
                        .header("Authorization", bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Cannot Update","phoneNumber":"+15551234567"}
                                """))
                .andExpect(status().isConflict());

        long missingUserId = uniqueId();
        mockMvc.perform(get("/api/users/" + missingUserId)
                        .header("Authorization", bearer(token(email, missingUserId))))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/users/internal")
                        .header("X-Internal-Token", "test-internal-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profile(
                                userId, "Different Email", "different" + userId + "@example.test"))))
                .andExpect(status().isConflict());
    }

    private UserProfileRequest profile(long userId, String name, String email) {
        return new UserProfileRequest(userId, name, email, null);
    }

    private long uniqueId() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000L, Long.MAX_VALUE);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String token(String email, long userId) {
        return token(email, userId, Instant.now().plusSeconds(3600));
    }

    private String expiredToken(String email, long userId) {
        return token(email, userId, Instant.now().minusSeconds(60));
    }

    private String token(String email, long userId, Instant expiration) {
        SecretKey key = Keys.hmacShaKeyFor(
                Decoders.BASE64.decode(JwtTestSecret.value()));
        Instant issuedAt = expiration.isBefore(Instant.now())
                ? expiration.minusSeconds(120)
                : Instant.now();
        return Jwts.builder()
                .subject(email)
                .claim("userId", userId)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiration))
                .signWith(key)
                .compact();
    }
}
