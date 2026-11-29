package com.payvault.wallet.service;

import com.payvault.wallet.client.UserStatusClient;
import com.payvault.wallet.dto.UserStatusResponse;
import com.payvault.wallet.exception.UserDeactivatedException;
import com.payvault.wallet.exception.UserNotFoundException;
import com.payvault.wallet.exception.UserStatusUnavailableException;
import feign.FeignException;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Collection;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserStatusServiceTest {

    @Mock
    private UserStatusClient userStatusClient;

    private UserStatusService userStatusService;

    @BeforeEach
    void setUp() {
        userStatusService = new UserStatusService(userStatusClient, "test-internal-token");
    }

    @Test
    void sendsSharedInternalTokenAndAcceptsActiveUser() {
        when(userStatusClient.getStatus(31L, "test-internal-token"))
                .thenReturn(new UserStatusResponse(31L, true));

        userStatusService.assertActive(31L);

        verify(userStatusClient).getStatus(31L, "test-internal-token");
    }

    @Test
    void rejectsDeactivatedAndMissingUsers() {
        when(userStatusClient.getStatus(31L, "test-internal-token"))
                .thenReturn(new UserStatusResponse(31L, false));
        when(userStatusClient.getStatus(32L, "test-internal-token"))
                .thenThrow(feignException(404));

        assertThatThrownBy(() -> userStatusService.assertActive(31L))
                .isInstanceOf(UserDeactivatedException.class);
        assertThatThrownBy(() -> userStatusService.assertActive(32L))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void failsClosedWhenUserStatusServiceIsUnavailableOrResponseIsInvalid() {
        when(userStatusClient.getStatus(31L, "test-internal-token"))
                .thenThrow(feignException(503));
        when(userStatusClient.getStatus(32L, "test-internal-token"))
                .thenReturn(new UserStatusResponse(999L, true));

        assertThatThrownBy(() -> userStatusService.assertActive(31L))
                .isInstanceOf(UserStatusUnavailableException.class);
        assertThatThrownBy(() -> userStatusService.assertActive(32L))
                .isInstanceOf(UserStatusUnavailableException.class);
    }

    private FeignException feignException(int status) {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://user-service/api/users/internal/31/status",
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
