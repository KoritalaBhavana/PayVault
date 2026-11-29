package com.payvault.wallet.service;

import com.payvault.wallet.client.UserStatusClient;
import com.payvault.wallet.dto.UserStatusResponse;
import com.payvault.wallet.exception.UserDeactivatedException;
import com.payvault.wallet.exception.UserNotFoundException;
import com.payvault.wallet.exception.UserStatusUnavailableException;
import feign.FeignException;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class UserStatusService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(UserStatusService.class);

    private final UserStatusClient userStatusClient;
    private final String internalToken;

    public UserStatusService(
            UserStatusClient userStatusClient,
            @Value("${payvault.internal.token}") String internalToken) {
        this.userStatusClient = userStatusClient;
        this.internalToken = internalToken;
    }

    public void assertActive(Long userId) {
        UserStatusResponse status;
        try {
            status = userStatusClient.getStatus(userId, internalToken);
        } catch (FeignException.NotFound exception) {
            throw new UserNotFoundException(userId);
        } catch (FeignException exception) {
            Throwable rootCause = rootCause(exception);
            LOGGER.warn(
                    "User status lookup failed for user {} with HTTP status {}, exceptionType={}, causeType={}",
                    userId,
                    exception.status(),
                    exception.getClass().getSimpleName(),
                    rootCause.getClass().getSimpleName());
            throw new UserStatusUnavailableException();
        }

        if (status == null || status.userId() == null || !userId.equals(status.userId())) {
            throw new UserStatusUnavailableException();
        }
        if (!status.active()) {
            throw new UserDeactivatedException(userId);
        }
    }

    private Throwable rootCause(Throwable exception) {
        Throwable cause = exception;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }
}
