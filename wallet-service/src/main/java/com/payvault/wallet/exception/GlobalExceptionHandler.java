
package com.payvault.wallet.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Map<String, Object>> handleForbidden(ForbiddenException exception) {
        return response(HttpStatus.FORBIDDEN, "Forbidden", exception.getMessage());
    }

    @ExceptionHandler(InternalAuthenticationException.class)
    public ResponseEntity<Map<String, Object>> handleInternalAuthentication(
            InternalAuthenticationException exception) {
        return response(HttpStatus.UNAUTHORIZED, "Unauthorized", exception.getMessage());
    }

    @ExceptionHandler(WalletNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(WalletNotFoundException exception) {
        return response(HttpStatus.NOT_FOUND, "Not Found", exception.getMessage());
    }

    @ExceptionHandler(TransferOperationNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleTransferOperationNotFound(
            TransferOperationNotFoundException exception) {
        return response(HttpStatus.NOT_FOUND, "Not Found", exception.getMessage());
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleUserNotFound(UserNotFoundException exception) {
        return response(HttpStatus.NOT_FOUND, "Not Found", exception.getMessage());
    }

    @ExceptionHandler(UserDeactivatedException.class)
    public ResponseEntity<Map<String, Object>> handleDeactivatedUser(
            UserDeactivatedException exception) {
        return response(HttpStatus.FORBIDDEN, "Forbidden", exception.getMessage());
    }

    @ExceptionHandler(UserStatusUnavailableException.class)
    public ResponseEntity<Map<String, Object>> handleUserStatusUnavailable(
            UserStatusUnavailableException exception) {
        return response(HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable",
                exception.getMessage());
    }

    @ExceptionHandler({
            InvalidAmountException.class,
            InvalidUserIdException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class
    })
    public ResponseEntity<Map<String, Object>> handleBadRequest(Exception exception) {
        return response(HttpStatus.BAD_REQUEST, "Bad Request", exception.getMessage());
    }

    @ExceptionHandler({
            WalletAlreadyExistsException.class,
            InsufficientBalanceException.class,
            IdempotencyConflictException.class,
            DataIntegrityViolationException.class
    })
    public ResponseEntity<Map<String, Object>> handleConflict(Exception exception) {
        if (exception instanceof DataIntegrityViolationException) {
            logDatabaseFailure("Wallet persistence conflict", exception);
        }
        String message = exception instanceof DataIntegrityViolationException
                ? "Wallet operation conflicts with existing data"
                : exception.getMessage();
        return response(HttpStatus.CONFLICT, "Conflict", message);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception exception) {
        Throwable rootCause = rootCause(exception);
        if (rootCause instanceof SQLException sqlException) {
            LOGGER.error(
                    "Unexpected Wallet Service failure: exceptionType={}, sqlState={}, vendorCode={}",
                    rootCause.getClass().getName(),
                    sqlException.getSQLState(),
                    sqlException.getErrorCode());
        } else {
            LOGGER.error(
                    "Unexpected Wallet Service failure: exceptionType={}, causeType={}",
                    exception.getClass().getName(),
                    rootCause.getClass().getName());
        }
        return response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal Server Error",
                "An unexpected error occurred");
    }

    private ResponseEntity<Map<String, Object>> response(
            HttpStatus status,
            String error,
            String message) {

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now());
        body.put("status", status.value());
        body.put("error", error);
        body.put("message", message);

        return ResponseEntity.status(status).body(body);
    }

    private void logDatabaseFailure(String event, Throwable exception) {
        Throwable rootCause = rootCause(exception);
        if (rootCause instanceof SQLException sqlException) {
            LOGGER.warn(
                    "{}: sqlState={}, vendorCode={}",
                    event,
                    sqlException.getSQLState(),
                    sqlException.getErrorCode());
        } else {
            LOGGER.warn(
                    "{}: exceptionType={}, causeType={}",
                    event,
                    exception.getClass().getName(),
                    rootCause.getClass().getName());
        }
    }

    private Throwable rootCause(Throwable exception) {
        Throwable cause = exception;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(
            IllegalArgumentException exception) {
        return response(HttpStatus.BAD_REQUEST, "Bad Request", exception.getMessage());
    }
}