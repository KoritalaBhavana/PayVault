package com.payvault.wallet;

import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.client.UserStatusClient;
import com.payvault.wallet.dto.UserStatusResponse;
import com.payvault.wallet.repository.WalletRepository;
import com.payvault.wallet.repository.WalletTransferOperationRepository;
import feign.FeignException;
import feign.Request;
import feign.Response;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "payvault.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWYwMTIzNDU2Nzg5YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZg==",
        "payvault.internal.token=wallet-test-internal-token",
        "spring.datasource.url=jdbc:h2:mem:wallet-api-tests;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false"
})
class WalletApiIntegrationTests {

    private static final String INTERNAL_TOKEN = "wallet-test-internal-token";
    private static final SecretKey TEST_KEY = Keys.hmacShaKeyFor(Decoders.BASE64.decode(
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWYwMTIzNDU2Nzg5YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZg=="
    ));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private WalletTransferOperationRepository transferOperationRepository;

    @MockitoBean
    private UserStatusClient userStatusClient;

    @BeforeEach
    void allowActiveUsersByDefault() {
        when(userStatusClient.getStatus(anyLong(), eq(INTERNAL_TOKEN)))
                .thenAnswer(invocation -> new UserStatusResponse(
                        invocation.getArgument(0),
                        true));
    }

    @Test
    void actuatorHealthIsPublicWithoutExposingDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());

        mockMvc.perform(get("/api/wallet/user/123"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void ownerCanCreateReadDepositAndWithdrawWallet() throws Exception {
        long userId = newUserId();
        String jwt = jwt(userId, Instant.now().plusSeconds(600));

        mockMvc.perform(post("/api/wallet/create/{userId}", userId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.balance").value(0.00));

        mockMvc.perform(put("/api/wallet/deposit/{userId}", userId)
                        .queryParam("amount", "50.00")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(50.00));

        mockMvc.perform(put("/api/wallet/withdraw/{userId}", userId)
                        .queryParam("amount", "12.50")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(37.50));

        mockMvc.perform(get("/api/wallet/user/{userId}", userId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(37.50));

        Wallet wallet = walletRepository.findByUserId(userId).orElseThrow();
        assertThat(wallet.getBalance()).isEqualByComparingTo("37.50");
    }

    @Test
    void rejectsDuplicatesInvalidAmountsAndInsufficientFunds() throws Exception {
        long userId = newUserId();
        String jwt = jwt(userId, Instant.now().plusSeconds(600));
        createWallet(userId, jwt);

        mockMvc.perform(post("/api/wallet/create/{userId}", userId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/wallet/deposit/{userId}", userId)
                        .queryParam("amount", "0")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/wallet/deposit/{userId}", userId)
                        .queryParam("amount", "1.001")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/wallet/withdraw/{userId}", userId)
                        .queryParam("amount", "0.01")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isConflict());

        assertThat(walletRepository.findByUserId(userId).orElseThrow().getBalance())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void requiresValidJwtAndEnforcesOwnership() throws Exception {
        long ownerId = newUserId();
        long otherId = newUserId();
        String ownerJwt = jwt(ownerId, Instant.now().plusSeconds(600));

        mockMvc.perform(get("/api/wallet/user/{userId}", ownerId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/wallet/user/{userId}", ownerId)
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/wallet/user/{userId}", ownerId)
                        .header("Authorization",
                                "Bearer " + jwt(ownerId, Instant.now().minusSeconds(60))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/wallet/user/{userId}", ownerId)
                        .header("Authorization", "Bearer " + hs256Jwt(ownerId)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/wallet/user/{userId}", otherId)
                        .header("Authorization", "Bearer " + ownerJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalMutationsRequireTheSharedInternalToken() throws Exception {
        long userId = newUserId();
        createWallet(userId, jwt(userId, Instant.now().plusSeconds(600)));

        mockMvc.perform(put("/api/wallet/internal/deposit/{userId}", userId)
                        .queryParam("amount", "2.00"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/wallet/internal/deposit/{userId}", userId)
                        .queryParam("amount", "2.00")
                        .header("X-PayVault-Internal", "wrong-token"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/wallet/internal/deposit/{userId}", userId)
                        .queryParam("amount", "2.00")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(2.00));
    }

    @Test
    void internalTransferIsProtectedAtomicAndIdempotent() throws Exception {
        long senderId = newUserId();
        long receiverId = newUserId();
        walletRepository.saveAndFlush(new Wallet(senderId, new BigDecimal("100.00")));
        walletRepository.saveAndFlush(new Wallet(receiverId, new BigDecimal("20.00")));
        String payload = """
                {"senderUserId":%d,"receiverUserId":%d,"amount":25.00}
                """.formatted(senderId, receiverId);

        mockMvc.perform(post("/api/wallet/internal/transfers")
                        .header("Idempotency-Key", "api-transfer-1")
                        .contentType("application/json")
                        .content(payload))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/wallet/internal/transfers")
                        .header("X-PayVault-Internal", "wrong-token")
                        .header("Idempotency-Key", "api-transfer-1")
                        .contentType("application/json")
                        .content(payload))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/wallet/internal/transfers")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN)
                        .header("Idempotency-Key", "api-transfer-1")
                        .contentType("application/json")
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.senderBalance").value(75.00))
                .andExpect(jsonPath("$.receiverBalance").value(45.00));

        mockMvc.perform(get(
                        "/api/wallet/internal/transfers/{idempotencyKey}",
                        "api-transfer-1"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(
                        "/api/wallet/internal/transfers/{idempotencyKey}",
                        "api-transfer-1")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(post("/api/wallet/internal/transfers")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN)
                        .header("Idempotency-Key", "api-transfer-1")
                        .contentType("application/json")
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.senderBalance").value(75.00))
                .andExpect(jsonPath("$.receiverBalance").value(45.00));

        mockMvc.perform(post("/api/wallet/internal/transfers")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN)
                        .header("Idempotency-Key", "api-transfer-1")
                        .contentType("application/json")
                        .content("""
                                {"senderUserId":%d,"receiverUserId":%d,"amount":26.00}
                                """.formatted(senderId, receiverId)))
                .andExpect(status().isConflict());

        assertThat(walletRepository.findByUserId(senderId).orElseThrow().getBalance())
                .isEqualByComparingTo("75.00");
        assertThat(walletRepository.findByUserId(receiverId).orElseThrow().getBalance())
                .isEqualByComparingTo("45.00");
        assertThat(transferOperationRepository.findById("api-transfer-1")).isPresent();
    }

    @Test
    void internalTransferRejectsInsufficientFundsInactiveUsersAndSelfTransfer()
            throws Exception {
        long senderId = newUserId();
        long receiverId = newUserId();
        walletRepository.saveAndFlush(new Wallet(senderId, new BigDecimal("4.00")));
        walletRepository.saveAndFlush(new Wallet(receiverId, new BigDecimal("8.00")));

        mockMvc.perform(post("/api/wallet/internal/transfers")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN)
                        .header("Idempotency-Key", "api-transfer-low")
                        .contentType("application/json")
                        .content("""
                                {"senderUserId":%d,"receiverUserId":%d,"amount":5.00}
                                """.formatted(senderId, receiverId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_BALANCE"));

        mockMvc.perform(post("/api/wallet/internal/transfers")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN)
                        .header("Idempotency-Key", "api-transfer-self")
                        .contentType("application/json")
                        .content("""
                                {"senderUserId":%d,"receiverUserId":%d,"amount":1.00}
                                """.formatted(senderId, senderId)))
                .andExpect(status().isBadRequest());

        when(userStatusClient.getStatus(receiverId, INTERNAL_TOKEN))
                .thenReturn(new UserStatusResponse(receiverId, false));
        mockMvc.perform(post("/api/wallet/internal/transfers")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN)
                        .header("Idempotency-Key", "api-transfer-inactive")
                        .contentType("application/json")
                        .content("""
                                {"senderUserId":%d,"receiverUserId":%d,"amount":1.00}
                                """.formatted(senderId, receiverId)))
                .andExpect(status().isForbidden());

        assertThat(walletRepository.findByUserId(senderId).orElseThrow().getBalance())
                .isEqualByComparingTo("4.00");
        assertThat(walletRepository.findByUserId(receiverId).orElseThrow().getBalance())
                .isEqualByComparingTo("8.00");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void internalTransferRejectsMissingWalletWithoutChangingSenderBalance()
            throws Exception {
        long senderId = newUserId();
        long receiverId = newUserId();
        walletRepository.saveAndFlush(new Wallet(senderId, new BigDecimal("25.00")));

        mockMvc.perform(post("/api/wallet/internal/transfers")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN)
                        .header("Idempotency-Key", "missing-receiver-wallet")
                        .contentType("application/json")
                        .content("""
                                {"senderUserId":%d,"receiverUserId":%d,"amount":5.00}
                                """.formatted(senderId, receiverId)))
                .andExpect(status().isNotFound());

        assertThat(walletRepository.findByUserId(senderId).orElseThrow().getBalance())
                .isEqualByComparingTo("25.00");
        assertThat(walletRepository.findByUserId(receiverId)).isEmpty();
        assertThat(transferOperationRepository.findById("missing-receiver-wallet"))
                .isEmpty();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void atomicTransferRollsBackSenderDebitIfReceiverCreditCannotPersist()
            throws Exception {
        long senderId = newUserId();
        long receiverId = newUserId();
        BigDecimal maximumBalance = new BigDecimal("99999999999999999.99");
        walletRepository.saveAndFlush(new Wallet(senderId, new BigDecimal("10.00")));
        walletRepository.saveAndFlush(new Wallet(receiverId, maximumBalance));

        mockMvc.perform(post("/api/wallet/internal/transfers")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN)
                        .header("Idempotency-Key", "atomic-overflow")
                        .contentType("application/json")
                        .content("""
                                {"senderUserId":%d,"receiverUserId":%d,"amount":1.00}
                                """.formatted(senderId, receiverId)))
                .andExpect(status().isConflict());

        assertThat(walletRepository.findByUserId(senderId).orElseThrow().getBalance())
                .isEqualByComparingTo("10.00");
        assertThat(walletRepository.findByUserId(receiverId).orElseThrow().getBalance())
                .isEqualByComparingTo(maximumBalance);
        assertThat(transferOperationRepository.findById("atomic-overflow"))
                .isEmpty();
    }

    @Test
    void rejectsDeactivatedAndNonexistentUsersWithoutWalletMutation() throws Exception {
        long deactivatedId = newUserId();
        String deactivatedJwt = jwt(deactivatedId, Instant.now().plusSeconds(600));
        createWallet(deactivatedId, deactivatedJwt);
        when(userStatusClient.getStatus(deactivatedId, INTERNAL_TOKEN))
                .thenReturn(new UserStatusResponse(deactivatedId, false));

        mockMvc.perform(put("/api/wallet/deposit/{userId}", deactivatedId)
                        .queryParam("amount", "10.00")
                        .header("Authorization", "Bearer " + deactivatedJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/wallet/withdraw/{userId}", deactivatedId)
                        .queryParam("amount", "1.00")
                        .header("Authorization", "Bearer " + deactivatedJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/wallet/internal/deposit/{userId}", deactivatedId)
                        .queryParam("amount", "10.00")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/wallet/internal/withdraw/{userId}", deactivatedId)
                        .queryParam("amount", "1.00")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN))
                .andExpect(status().isForbidden());

        assertThat(walletRepository.findByUserId(deactivatedId).orElseThrow().getBalance())
                .isEqualByComparingTo(BigDecimal.ZERO);

        long missingId = newUserId();
        when(userStatusClient.getStatus(missingId, INTERNAL_TOKEN))
                .thenThrow(feignException(404, missingId));
        mockMvc.perform(post("/api/wallet/create/{userId}", missingId)
                        .header("Authorization",
                                "Bearer " + jwt(missingId, Instant.now().plusSeconds(600))))
                .andExpect(status().isNotFound());
        assertThat(walletRepository.findByUserId(missingId)).isEmpty();
    }

    @Test
    void failsClosedWhenUserServiceIsUnavailable() throws Exception {
        long userId = newUserId();
        when(userStatusClient.getStatus(userId, INTERNAL_TOKEN))
                .thenThrow(feignException(503, userId));

        mockMvc.perform(post("/api/wallet/create/{userId}", userId)
                        .header("Authorization",
                                "Bearer " + jwt(userId, Instant.now().plusSeconds(600))))
                .andExpect(status().isServiceUnavailable());
        assertThat(walletRepository.findByUserId(userId)).isEmpty();

        long existingId = newUserId();
        String jwt = jwt(existingId, Instant.now().plusSeconds(600));
        createWallet(existingId, jwt);
        when(userStatusClient.getStatus(existingId, INTERNAL_TOKEN))
                .thenThrow(feignException(503, existingId));

        mockMvc.perform(put("/api/wallet/internal/withdraw/{userId}", existingId)
                        .queryParam("amount", "1.00")
                        .header("X-PayVault-Internal", INTERNAL_TOKEN))
                .andExpect(status().isServiceUnavailable());
        assertThat(walletRepository.findByUserId(existingId).orElseThrow().getBalance())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    private void createWallet(long userId, String jwt) throws Exception {
        mockMvc.perform(post("/api/wallet/create/{userId}", userId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk());
    }

    private String jwt(long userId, Instant expiresAt) {
        Instant issuedAt = expiresAt.isBefore(Instant.now())
                ? expiresAt.minusSeconds(120)
                : Instant.now();
        return Jwts.builder()
                .subject("wallet-test@payvault.local")
                .claim("userId", userId)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(TEST_KEY)
                .compact();
    }

    private String hs256Jwt(long userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject("wallet-test@payvault.local")
                .claim("userId", userId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .signWith(TEST_KEY, Jwts.SIG.HS256)
                .compact();
    }

    private long newUserId() {
        return 900_000_000L + ThreadLocalRandom.current().nextLong(1_000_000L);
    }

    private FeignException feignException(int status, long userId) {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://user-service/api/users/internal/" + userId + "/status",
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                null);
        Response response = Response.builder()
                .status(status)
                .reason("test response")
                .request(request)
                .headers(Map.<String, Collection<String>>of())
                .build();
        return FeignException.errorStatus("UserStatusClient#getStatus", response);
    }
}
