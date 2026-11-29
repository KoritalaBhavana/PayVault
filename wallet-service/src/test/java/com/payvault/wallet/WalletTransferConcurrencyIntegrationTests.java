package com.payvault.wallet;

import com.payvault.wallet.client.UserStatusClient;
import com.payvault.wallet.dto.InternalTransferRequest;
import com.payvault.wallet.dto.InternalTransferResponse;
import com.payvault.wallet.dto.UserStatusResponse;
import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.repository.WalletRepository;
import com.payvault.wallet.repository.WalletTransferOperationRepository;
import com.payvault.wallet.exception.UserStatusUnavailableException;
import com.payvault.wallet.service.WalletTransferService;
import feign.FeignException;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@SpringBootTest
@TestPropertySource(properties = {
        "payvault.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWYwMTIzNDU2Nzg5YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZg==",
        "payvault.internal.token=wallet-concurrency-test-token",
        "spring.datasource.url=jdbc:h2:mem:wallet-concurrency-tests;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false"
})
class WalletTransferConcurrencyIntegrationTests {

    private static final String INTERNAL_TOKEN = "wallet-concurrency-test-token";

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private WalletTransferOperationRepository operationRepository;

    @Autowired
    private WalletTransferService walletTransferService;

    @MockitoBean
    private UserStatusClient userStatusClient;

    @Test
    void concurrentDuplicateRequestsApplyOneAtomicTransfer() throws Exception {
        long senderId = 987_654_321L;
        long receiverId = 987_654_322L;
        walletRepository.saveAndFlush(
                new Wallet(senderId, new BigDecimal("100.00")));
        walletRepository.saveAndFlush(
                new Wallet(receiverId, new BigDecimal("0.00")));
        when(userStatusClient.getStatus(anyLong(), eq(INTERNAL_TOKEN)))
                .thenAnswer(invocation -> new UserStatusResponse(
                        invocation.getArgument(0), true));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<InternalTransferResponse> first = executor.submit(() -> {
                ready.countDown();
                start.await();
                return walletTransferService.transfer(
                        "concurrent-transfer",
                        new InternalTransferRequest(
                                senderId, receiverId, new BigDecimal("10.00")));
            });
            Future<InternalTransferResponse> second = executor.submit(() -> {
                ready.countDown();
                start.await();
                return walletTransferService.transfer(
                        "concurrent-transfer",
                        new InternalTransferRequest(
                                senderId, receiverId, new BigDecimal("10.00")));
            });

            ready.await();
            start.countDown();
            assertThat(first.get().status()).isEqualTo("COMPLETED");
            assertThat(second.get().status()).isEqualTo("COMPLETED");
        } finally {
            executor.shutdownNow();
        }

        assertThat(walletRepository.findByUserId(senderId).orElseThrow().getBalance())
                .isEqualByComparingTo("90.00");
        assertThat(walletRepository.findByUserId(receiverId).orElseThrow().getBalance())
                .isEqualByComparingTo("10.00");
        assertThat(operationRepository.findById("concurrent-transfer")).isPresent();
    }

    @Test
    void userStatusFailureRollsBackOperationAndLeavesWalletsUnchanged() {
        long senderId = 987_654_331L;
        long receiverId = 987_654_332L;
        String idempotencyKey = "user-status-unavailable";
        walletRepository.saveAndFlush(
                new Wallet(senderId, new BigDecimal("100.00")));
        walletRepository.saveAndFlush(
                new Wallet(receiverId, new BigDecimal("0.00")));
        when(userStatusClient.getStatus(senderId, INTERNAL_TOKEN))
                .thenThrow(userServiceUnavailable());

        assertThatThrownBy(() -> walletTransferService.transfer(
                idempotencyKey,
                new InternalTransferRequest(
                        senderId, receiverId, new BigDecimal("10.00"))))
                .isInstanceOf(UserStatusUnavailableException.class);

        assertThat(operationRepository.findById(idempotencyKey)).isEmpty();
        assertThat(walletRepository.findByUserId(senderId).orElseThrow().getBalance())
                .isEqualByComparingTo("100.00");
        assertThat(walletRepository.findByUserId(receiverId).orElseThrow().getBalance())
                .isEqualByComparingTo("0.00");
    }

    private FeignException userServiceUnavailable() {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://user-service/api/users/internal/987654331/status",
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                null);
        Response response = Response.builder()
                .status(503)
                .reason("service unavailable")
                .request(request)
                .headers(Map.<String, Collection<String>>of())
                .build();
        return FeignException.errorStatus("UserStatusClient#getStatus", response);
    }
}
