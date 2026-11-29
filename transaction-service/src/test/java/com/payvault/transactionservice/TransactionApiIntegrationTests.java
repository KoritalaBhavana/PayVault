package com.payvault.transactionservice;

import com.payvault.transactionservice.client.InternalTransferRequest;
import com.payvault.transactionservice.client.InternalTransferResponse;
import com.payvault.transactionservice.client.WalletClient;
import com.payvault.transactionservice.entity.Transaction;
import com.payvault.transactionservice.entity.TransactionStatus;
import com.payvault.transactionservice.repository.TransactionRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import feign.FeignException;
import feign.Request;
import feign.Response;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
        "payvault.internal.token=transaction-test-internal-token",
        "spring.datasource.url=jdbc:h2:mem:transaction-api-tests;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false"
})
class TransactionApiIntegrationTests {

    private static final String INTERNAL_TOKEN = "transaction-test-internal-token";
    private static final SecretKey TEST_KEY = Keys.hmacShaKeyFor(
            Decoders.BASE64.decode(
                    "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWYwMTIzNDU2Nzg5YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZg=="));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TransactionRepository transactionRepository;

    @MockitoBean
    private WalletClient walletClient;

    @Test
    void actuatorHealthIsPublicWithoutExposingDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());

        mockMvc.perform(get("/api/transactions/sent/123"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsAuthCompatibleHs512TokenAndReplaysSameTransferIdempotently()
            throws Exception {
        long senderId = newUserId();
        long receiverId = newUserId();
        String key = "api-transfer-" + senderId;
        String jwt = jwt(senderId, Instant.now().plusSeconds(600));
        when(walletClient.getTransferResult(key, INTERNAL_TOKEN))
                .thenThrow(walletException(404));
        when(walletClient.transfer(
                eq(INTERNAL_TOKEN), eq(key), any(InternalTransferRequest.class)))
                .thenAnswer(invocation -> {
                    InternalTransferRequest request = invocation.getArgument(2);
                    return new InternalTransferResponse(
                            key,
                            request.senderUserId(),
                            request.receiverUserId(),
                            request.amount(),
                            "COMPLETED",
                            new BigDecimal("90.00"),
                            new BigDecimal("10.00"),
                            null,
                            null);
                });

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "10.00")
                        .param("note", "review")
                        .header("Authorization", "Bearer " + jwt)
                        .header("Idempotency-Key", key))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.transactionReference").isNotEmpty());

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "10.00")
                        .param("note", "review")
                        .header("Authorization", "Bearer " + jwt)
                        .header("Idempotency-Key", key))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "11.00")
                        .param("note", "review")
                        .header("Authorization", "Bearer " + jwt)
                        .header("Idempotency-Key", key))
                .andExpect(status().isConflict());

        assertThat(transactionRepository.findByIdempotencyKey(key)).isPresent();
        verify(walletClient).transfer(
                eq(INTERNAL_TOKEN), eq(key), any(InternalTransferRequest.class));
    }

    @Test
    void retriesAnUncertainTransferByReconcilingItsWalletOperation() throws Exception {
        long senderId = newUserId();
        long receiverId = newUserId();
        String key = "reconcile-" + senderId;
        String jwt = jwt(senderId, Instant.now().plusSeconds(600));
        when(walletClient.getTransferResult(key, INTERNAL_TOKEN))
                .thenThrow(walletException(404))
                .thenThrow(walletException(404))
                .thenThrow(walletException(404))
                .thenReturn(new InternalTransferResponse(
                        key, senderId, receiverId, new BigDecimal("3.00"),
                        "COMPLETED", new BigDecimal("7.00"),
                        new BigDecimal("3.00"), null, null));
        when(walletClient.transfer(
                eq(INTERNAL_TOKEN), eq(key), any(InternalTransferRequest.class)))
                .thenThrow(walletException(503));

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "3.00")
                        .header("Authorization", "Bearer " + jwt)
                        .header("Idempotency-Key", key))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("TRANSFER_RECONCILIATION_REQUIRED"));

        assertThat(transactionRepository.findByIdempotencyKey(key).orElseThrow()
                .getStatus()).isEqualTo(TransactionStatus.RECOVERY_REQUIRED);

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "3.00")
                        .header("Authorization", "Bearer " + jwt)
                        .header("Idempotency-Key", key))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        assertThat(transactionRepository.findByIdempotencyKey(key).orElseThrow()
                .getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        verify(walletClient, org.mockito.Mockito.times(2)).transfer(
                eq(INTERNAL_TOKEN), eq(key), any(InternalTransferRequest.class));
    }

    @Test
    void rejectsMissingInvalidAndExpiredTokensAndCrossUserTransfers() throws Exception {
        long senderId = newUserId();
        long receiverId = newUserId();

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "1.00")
                        .header("Idempotency-Key", "missing-token"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "1.00")
                        .header("Authorization", "Bearer invalid.token.value")
                        .header("Idempotency-Key", "invalid-token"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "1.00")
                        .header("Authorization", "Bearer " + hs256Jwt(senderId))
                        .header("Idempotency-Key", "wrong-algorithm"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "1.00")
                        .header("Authorization", "Bearer " + jwtWithoutUserId())
                        .header("Idempotency-Key", "missing-user-id"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "1.00")
                        .header("Authorization", "Bearer " + jwt(
                                senderId, Instant.now().minusSeconds(10)))
                        .header("Idempotency-Key", "expired-token"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(senderId))
                        .param("receiverUserId", Long.toString(receiverId))
                        .param("amount", "1.00")
                        .header("Authorization", "Bearer " + jwt(
                                senderId + 1, Instant.now().plusSeconds(600)))
                        .header("Idempotency-Key", "cross-user"))
                .andExpect(status().isForbidden());

        verify(walletClient, never()).transfer(
                any(), any(), any());
    }

    @Test
    void historyIsParticipantScopedAndStatusesCannotBeChangedByUsers()
            throws Exception {
        long senderId = newUserId();
        long receiverId = newUserId();
        long unrelatedId = newUserId();
        Transaction transaction = new Transaction();
        transaction.setTransactionReference("TXN-" + senderId);
        transaction.setSenderUserId(senderId);
        transaction.setReceiverUserId(receiverId);
        transaction.setAmount(new BigDecimal("2.00"));
        transaction.setStatus(TransactionStatus.PENDING);
        transaction.setCreatedAt(java.time.LocalDateTime.now());
        transactionRepository.saveAndFlush(transaction);

        mockMvc.perform(get("/api/transactions/{id}", transaction.getId())
                        .header("Authorization", "Bearer " + jwt(
                                unrelatedId, Instant.now().plusSeconds(600))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/transactions/status/PENDING")
                        .header("Authorization", "Bearer " + jwt(
                                senderId, Instant.now().plusSeconds(600))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].senderUserId").value(senderId));

        mockMvc.perform(put("/api/transactions/{id}/status", transaction.getId())
                        .param("status", "COMPLETED")
                        .header("Authorization", "Bearer " + jwt(
                                senderId, Instant.now().plusSeconds(600))))
                .andExpect(status().isForbidden());
    }

    @Test
    void requiresIdempotencyKeyAndRejectsSelfTransferAndAmountErrors()
            throws Exception {
        long userId = newUserId();
        String auth = "Bearer " + jwt(userId, Instant.now().plusSeconds(600));
        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(userId))
                        .param("receiverUserId", Long.toString(userId + 1))
                        .param("amount", "1.00")
                        .header("Authorization", auth))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(userId))
                        .param("receiverUserId", Long.toString(userId))
                        .param("amount", "1.00")
                        .header("Authorization", auth)
                        .header("Idempotency-Key", "self-transfer"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/transactions/transfer")
                        .param("senderUserId", Long.toString(userId))
                        .param("receiverUserId", Long.toString(userId + 1))
                        .param("amount", "0")
                        .header("Authorization", auth)
                        .header("Idempotency-Key", "zero-amount"))
                .andExpect(status().isBadRequest());
    }

    private String jwt(long userId, Instant expiration) {
        Instant issuedAt = expiration.isBefore(Instant.now())
                ? expiration.minusSeconds(60)
                : Instant.now();
        return Jwts.builder()
                .subject("transaction-test@payvault.local")
                .claim("userId", userId)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiration))
                .signWith(TEST_KEY)
                .compact();
    }

    private String hs256Jwt(long userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject("transaction-test@payvault.local")
                .claim("userId", userId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .signWith(TEST_KEY, Jwts.SIG.HS256)
                .compact();
    }

    private String jwtWithoutUserId() {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject("transaction-test@payvault.local")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .signWith(TEST_KEY)
                .compact();
    }

    private FeignException walletException(int status) {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://wallet-service/api/wallet/internal/transfers/test",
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
        return FeignException.errorStatus("WalletClient#getTransferResult", response);
    }

    private long newUserId() {
        return 800_000_000L + ThreadLocalRandom.current().nextLong(1_000_000L);
    }
}
